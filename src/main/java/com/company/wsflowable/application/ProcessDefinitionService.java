package com.company.wsflowable.application;

import com.company.wsflowable.contract.dto.admin.ProcessDefinitionView;
import com.company.wsflowable.domain.defstate.ProcessDefStateEntity;
import com.company.wsflowable.domain.defstate.ProcessDefStateRepository;
import com.company.wsflowable.workflow.engine.DeploymentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;

/**
 * 流程定义治理应用服务（FR-016、FR-017）：编排引擎部署与平台停用状态。
 */
@Service
public class ProcessDefinitionService {

    /** 公共定义使用的平台统一租户标识。 */
    public static final String PLATFORM_TENANT = "platform";

    private final DeploymentService deploymentService;
    private final ProcessDefStateRepository defStateRepository;

    public ProcessDefinitionService(DeploymentService deploymentService,
                                    ProcessDefStateRepository defStateRepository) {
        this.deploymentService = deploymentService;
        this.defStateRepository = defStateRepository;
    }

    /**
     * 部署新版本定义。
     *
     * @param files 资源文件
     * @return 最新定义视图
     */
    @Transactional
    public ProcessDefinitionView deploy(MultipartFile[] files) {
        return deploymentService.deploy(PLATFORM_TENANT, files);
    }

    /**
     * 停用定义：只阻止新发起，在途实例不受影响。
     *
     * @param processDefKey 定义键
     * @param operatorId    管理员 id
     */
    @Transactional
    public void disable(String processDefKey, String operatorId) {
        ProcessDefStateEntity state = defStateRepository
                .findFirstByProcessDefKeyAndTenantId(processDefKey, PLATFORM_TENANT);
        if (state == null) {
            state = new ProcessDefStateEntity();
            state.setProcessDefKey(processDefKey);
            state.setTenantId(PLATFORM_TENANT);
        }
        state.setEnabled(Boolean.FALSE);
        state.setUpdatedBy(operatorId);
        defStateRepository.save(state);
    }

    /**
     * 查询定义列表，并合并启用/停用治理状态。
     *
     * @param keyFilter 定义键过滤
     * @param page      页码
     * @param size      每页大小
     * @return 定义视图分页
     */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<ProcessDefinitionView> list(
            String keyFilter, int page, int size) {
        return deploymentService.list(keyFilter, page, size).map(view -> {
            Optional<ProcessDefStateEntity> state = defStateRepository
                    .findByProcessDefKeyAndTenantId(view.getProcessDefKey(), PLATFORM_TENANT);
            state.ifPresent(entity -> view.setEnabled(entity.getEnabled()));
            return view;
        });
    }
}
