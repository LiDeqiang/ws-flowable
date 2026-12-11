package com.company.wsflowable.workflow.action;

import org.flowable.engine.RuntimeService;
import org.springframework.stereotype.Component;

/**
 * 终止策略：删除流程实例，引擎级联关闭其全部任务（FR-026）。
 */
@Component
public class TerminateStrategy implements TaskActionStrategy {

    private final RuntimeService runtimeService;

    public TerminateStrategy(RuntimeService runtimeService) {
        this.runtimeService = runtimeService;
    }

    @Override
    public TaskAction supportedAction() {
        return TaskAction.TERMINATE;
    }

    @Override
    public void execute(TaskActionContext context) {
        String reason = context.getComment() == null ? "参与者终止流程" : context.getComment();
        runtimeService.deleteProcessInstance(context.getTask().getProcessInstanceId(), reason);
    }
}
