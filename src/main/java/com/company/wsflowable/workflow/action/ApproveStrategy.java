package com.company.wsflowable.workflow.action;

import org.flowable.engine.TaskService;
import org.springframework.stereotype.Component;

/**
 * 同意策略：完成当前任务，流程沿节点默认出口流转（FR-026）。
 */
@Component
public class ApproveStrategy implements TaskActionStrategy {

    private final TaskService taskService;

    public ApproveStrategy(TaskService taskService) {
        this.taskService = taskService;
    }

    @Override
    public TaskAction supportedAction() {
        return TaskAction.APPROVE;
    }

    @Override
    public void execute(TaskActionContext context) {
        taskService.complete(context.getTask().getId());
    }
}
