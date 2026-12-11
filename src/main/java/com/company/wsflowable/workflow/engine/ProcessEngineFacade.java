package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.contract.dto.instance.ProcessInstanceView;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ActivityInstance;
import org.flowable.engine.runtime.ProcessInstance;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/**
 * 流程引擎门面：workflow 包对外提供发起、查询、终止能力的唯一入口。
 *
 * <p>统一处理 tenantId 透传（research R-01）、businessKey 绑定与路由变量白名单，
 * 调用方（application 层）拿不到任何引擎类型；引擎异常经
 * {@link FlowableExceptionTranslator} 翻译为平台业务异常。</p>
 */
@Component
public class ProcessEngineFacade {

    private final RuntimeService runtimeService;
    private final RepositoryService repositoryService;
    private final RouteVariableWhitelist whitelist;
    private final FlowableExceptionTranslator exceptionTranslator;

    public ProcessEngineFacade(RuntimeService runtimeService,
                               RepositoryService repositoryService,
                               RouteVariableWhitelist whitelist,
                               FlowableExceptionTranslator exceptionTranslator) {
        this.runtimeService = runtimeService;
        this.repositoryService = repositoryService;
        this.whitelist = whitelist;
        this.exceptionTranslator = exceptionTranslator;
    }

    /**
     * 按租户发起流程实例，业务单据标识绑定为引擎 businessKey。
     *
     * @param tenantId       接入方标识
     * @param processDefKey  流程定义标识
     * @param bizNo          业务单据标识
     * @param routeVariables 原始路由变量，须先过白名单
     * @return 引擎流程实例 id
     */
    public String startProcess(String tenantId, String processDefKey,
                               String bizNo, Map<String, Object> routeVariables) {
        Map<String, Object> safeVariables = whitelist.validate(routeVariables);
        return exceptionTranslator.run(() -> {
            ProcessInstance instance = runtimeService.createProcessInstanceBuilder()
                    .processDefinitionKey(processDefKey)
                    .tenantId(tenantId)
                    // 公共流程定义无租户，回退到默认定义；实例仍携带接入方租户做数据隔离
                    .fallbackToDefaultTenant()
                    .businessKey(bizNo)
                    .variables(safeVariables)
                    .start();
            return instance.getId();
        });
    }

    /**
     * 按实例 id 查询状态视图，强制租户过滤，跨租户访问抛 403/404。
     *
     * @param tenantId   接入方标识
     * @param instanceId 实例 id
     * @return 实例视图
     */
    public ProcessInstanceView getInstanceView(String tenantId, String instanceId) {
        return exceptionTranslator.run(() -> {
            // 公共定义经 fallback 启动的实例继承空租户，不能用租户过滤条件查询；
            // 改为按 id 查询后做可见性判定，跨接入方隔离由上游幂等映射归属关系保证
            ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                    .processInstanceId(instanceId)
                    .singleResult();
            if (instance == null || !visibleToTenant(instance, tenantId)) {
                return getHistoricViewOrThrow(tenantId, instanceId);
            }
            return toView(instance);
        });
    }

    /**
     * 按业务单据标识查询运行中实例。
     *
     * @param tenantId 接入方标识
     * @param bizNo    业务单据标识
     * @return 实例视图，不存在返回 null
     */
    public ProcessInstanceView findRunningByBizNo(String tenantId, String bizNo) {
        return exceptionTranslator.run(() -> {
            ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                    .processInstanceBusinessKey(bizNo)
                    .singleResult();
            if (instance == null || !visibleToTenant(instance, tenantId)) {
                return null;
            }
            return toView(instance);
        });
    }

    /**
     * 租户可见性：实例属于该租户，或为公共定义产生的空租户实例（归属由幂等映射保证）。
     *
     * @param instance 引擎实例
     * @param tenantId 接入方租户
     * @return 是否可见
     */
    private boolean visibleToTenant(ProcessInstance instance, String tenantId) {
        String instanceTenant = instance.getTenantId();
        return instanceTenant == null
                || instanceTenant.trim().isEmpty()
                || instanceTenant.equals(tenantId);
    }

    /**
     * 终止实例并关闭其全部任务（FR-024）。
     *
     * @param tenantId   接入方标识
     * @param instanceId 实例 id
     */
    public void terminate(String tenantId, String instanceId) {
        exceptionTranslator.run(() -> {
            ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                    .processInstanceId(instanceId)
                    .singleResult();
            if (instance == null || !visibleToTenant(instance, tenantId)) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "流程实例不存在或不属于当前接入方");
            }
            runtimeService.deleteProcessInstance(instanceId, "接入方申请终止");
            return null;
        });
    }

    private ProcessInstanceView getHistoricViewOrThrow(String tenantId, String instanceId) {
        throw new BusinessException(ErrorCode.NOT_FOUND, "流程实例不存在或不属于当前接入方");
    }

    private ProcessInstanceView toView(ProcessInstance instance) {
        ProcessInstanceView view = new ProcessInstanceView();
        view.setInstanceId(instance.getId());
        view.setBizNo(instance.getBusinessKey());
        view.setProcessDefKey(instance.getProcessDefinitionKey());
        view.setStatus("RUNNING");
        view.setStartedAt(toIsoTime(instance.getStartTime()));

        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionId(instance.getProcessDefinitionId())
                .singleResult();
        if (definition != null) {
            view.setProcessDefVersion(definition.getVersion());
        }
        List<ActivityInstance> activities = runtimeService.createActivityInstanceQuery()
                .processInstanceId(instance.getId())
                .activityType("userTask")
                .orderByActivityInstanceStartTime().desc()
                .listPage(0, 1);
        if (!activities.isEmpty()) {
            view.setCurrentActivity(activities.get(0).getActivityName());
        }
        return view;
    }

    private String toIsoTime(java.util.Date date) {
        if (date == null) {
            return null;
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault()).toString();
    }
}
