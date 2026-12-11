package com.company.wsflowable.workflow.action;

import org.flowable.engine.RuntimeService;
import org.springframework.stereotype.Component;

/**
 * 撤回策略：将当前活动节点迁移回上一用户任务节点（FR-026）。
 * "后续任务尚未被任何人办理"的前置条件由应用服务依据历史数据校验。
 */
@Component
public class WithdrawStrategy implements TaskActionStrategy {

    private final RuntimeService runtimeService;

    public WithdrawStrategy(RuntimeService runtimeService) {
        this.runtimeService = runtimeService;
    }

    @Override
    public TaskAction supportedAction() {
        return TaskAction.WITHDRAW;
    }

    @Override
    public void execute(TaskActionContext context) {
        runtimeService.createChangeActivityStateBuilder()
                .processInstanceId(context.getTask().getProcessInstanceId())
                .moveActivityIdTo(
                        context.getTask().getTaskDefinitionKey(),
                        context.getTargetActivityId())
                .changeState();
    }
}
