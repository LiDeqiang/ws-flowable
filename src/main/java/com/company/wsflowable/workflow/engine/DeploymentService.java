package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.contract.dto.admin.ProcessDefinitionView;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.DeploymentBuilder;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;

/**
 * 流程定义部署门面（FR-014/015/017）。
 *
 * <p>统一封装多文件资源包与 zip 包两种部署入口；结构错误由引擎抛异常，经
 * {@link FlowableExceptionTranslator} 翻译为 400，保证部署整体失败不影响线上版本。
 * 版本号由引擎自动递增，在途实例继续绑定旧版本。</p>
 */
@Component
public class DeploymentService {

    private final RepositoryService repositoryService;
    private final FlowableExceptionTranslator exceptionTranslator;

    public DeploymentService(RepositoryService repositoryService,
                             FlowableExceptionTranslator exceptionTranslator) {
        this.repositoryService = repositoryService;
        this.exceptionTranslator = exceptionTranslator;
    }

    /**
     * 部署流程资源包。
     *
     * @param tenantId      租户标识（公共定义可传平台统一租户）
     * @param resourceFiles BPMN/DMN 资源，zip 包取第一个文件
     * @return 部署产生的最新定义视图
     */
    public ProcessDefinitionView deploy(String tenantId, MultipartFile[] resourceFiles) {
        if (resourceFiles == null || resourceFiles.length == 0) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "部署资源不能为空");
        }
        try {
            return doDeploy(tenantId, resourceFiles);
        } catch (org.flowable.common.engine.api.FlowableException
                | org.flowable.bpmn.exceptions.XMLException ex) {
            // 资源结构错误（XML 非法、流程定义不完整等）整体拒绝，翻译为 400，不留半成品
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED, "流程定义部署失败：" + ex.getMessage(), ex);
        }
    }

    private ProcessDefinitionView doDeploy(String tenantId, MultipartFile[] resourceFiles) {
        return exceptionTranslator.run(() -> {
            DeploymentBuilder builder = repositoryService.createDeployment()
                    .name("admin-deployment");
            // 公共定义以无租户部署，发起时经 fallbackToDefaultTenant 共享给全部接入方；
            // 仅当显式给出非空租户时才做租户隔离部署
            if (tenantId != null && !tenantId.isEmpty()) {
                builder.tenantId(tenantId);
            }
            boolean zipAttached = false;
            for (MultipartFile file : resourceFiles) {
                String filename = file.getOriginalFilename();
                if (filename == null) {
                    throw new BusinessException(ErrorCode.VALIDATION_FAILED, "资源缺少文件名");
                }
                try {
                    if (filename.endsWith(".zip") || filename.endsWith(".bar")) {
                        builder.addZipInputStream(new ZipInputStream(file.getInputStream()));
                        zipAttached = true;
                    } else {
                        builder.addInputStream(filename, file.getInputStream());
                    }
                } catch (IOException ex) {
                    throw new BusinessException(
                            ErrorCode.VALIDATION_FAILED, "部署资源读取失败：" + filename, ex);
                }
            }
            if (!zipAttached && resourceFiles.length == 1 && isZip(resourceFiles[0])) {
                // 单文件但扩展名不标准时的兜底
                try {
                    builder.addZipInputStream(new ZipInputStream(resourceFiles[0].getInputStream()));
                } catch (IOException ex) {
                    throw new BusinessException(ErrorCode.VALIDATION_FAILED, "压缩包读取失败", ex);
                }
            }
            Deployment deployment = builder.deploy();
            return latestView(deployment.getId(), tenantId);
        });
    }

    /**
     * 分页查询部署定义列表。
     *
     * @param keyFilter 定义键过滤，可空
     * @param page      页码（从 1 开始）
     * @param size      每页大小
     * @return 定义视图分页
     */
    public Page<ProcessDefinitionView> list(String keyFilter, int page, int size) {
        ProcessDefinitionQuery query = repositoryService.createProcessDefinitionQuery()
                .latestVersion()
                .orderByProcessDefinitionKey().asc();
        if (keyFilter != null && !keyFilter.trim().isEmpty()) {
            query.processDefinitionKeyLike("%" + keyFilter + "%");
        }
        long total = query.count();
        List<ProcessDefinition> definitions = query.listPage((page - 1) * size, size);
        List<ProcessDefinitionView> views = new ArrayList<>(definitions.size());
        for (ProcessDefinition definition : definitions) {
            views.add(toView(definition));
        }
        return new PageImpl<>(views, PageRequest.of(page - 1, size), total);
    }

    private ProcessDefinitionView latestView(String deploymentId, String tenantId) {
        ProcessDefinitionQuery query = repositoryService.createProcessDefinitionQuery()
                .deploymentId(deploymentId);
        if (tenantId != null && !tenantId.isEmpty()) {
            query.processDefinitionTenantId(tenantId);
        }
        ProcessDefinition definition = query.singleResult();
        if (definition == null) {
            throw new BusinessException(
                    ErrorCode.INTERNAL_ERROR, "部署完成但未找到流程定义，请检查资源内容");
        }
        return toView(definition);
    }

    private ProcessDefinitionView toView(ProcessDefinition definition) {
        ProcessDefinitionView view = new ProcessDefinitionView();
        view.setProcessDefKey(definition.getKey());
        view.setProcessDefName(definition.getName());
        view.setVersion(definition.getVersion());
        view.setDeploymentId(definition.getDeploymentId());
        Deployment deployment = repositoryService.createDeploymentQuery()
                .deploymentId(definition.getDeploymentId()).singleResult();
        if (deployment != null && deployment.getDeploymentTime() != null) {
            view.setDeploymentTime(deployment.getDeploymentTime().toInstant()
                    .atZone(ZoneId.systemDefault()).toLocalDateTime().toString());
        }
        view.setEnabled(Boolean.TRUE);
        return view;
    }

    private boolean isZip(MultipartFile file) {
        try {
            byte[] header = new byte[2];
            int read = file.getInputStream().read(header);
            return read == 2 && header[0] == 0x50 && header[1] == 0x4B;
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "压缩包读取失败", ex);
        }
    }
}
