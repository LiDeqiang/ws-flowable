package com.company.wsflowable.workflow.action;

import org.flowable.engine.TaskService;
import org.springframework.stereotype.Component;

/**
 * 转办策略：变更任务受理人，流程节点保持不变（FR-026）。
 * 原办理人留痕、新受理人获得任务，双条审计由应用服务记录。
 */
@Component
public class TransferStrategy implements TaskActionStrategy {

    private final TaskService taskService;

    public TransferStrategy(TaskService taskService) {
        this.taskService = taskService;
    }

    @Override
    public TaskAction supportedAction() {
        return TaskAction.TRANSFER;
    }

    @Override
    public void execute(TaskActionContext context) {
        taskService.setAssignee(context.getTask().getId(), context.getTargetUserId());
    }
}
