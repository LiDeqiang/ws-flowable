package com.company.wsflowable.workflow.action;

import org.flowable.engine.RuntimeService;
import org.springframework.stereotype.Component;

/**
 * 驳回策略：经引擎原生活动节点状态迁移退回到历史节点（research R-04，FR-026）。
 * 目标合法性（属于本实例实际经过的用户任务）由应用服务预先校验。
 */
@Component
public class RejectStrategy implements TaskActionStrategy {

    private final RuntimeService runtimeService;

    public RejectStrategy(RuntimeService runtimeService) {
        this.runtimeService = runtimeService;
    }

    @Override
    public TaskAction supportedAction() {
        return TaskAction.REJECT;
    }

    @Override
    public void execute(TaskActionContext context) {
        String processInstanceId = context.getTask().getProcessInstanceId();
        String currentActivityId = context.getTask().getTaskDefinitionKey();
        runtimeService.createChangeActivityStateBuilder()
                .processInstanceId(processInstanceId)
                .moveActivityIdTo(currentActivityId, context.getTargetActivityId())
                .changeState();
    }
}
