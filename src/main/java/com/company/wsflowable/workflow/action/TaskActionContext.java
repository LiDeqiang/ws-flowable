package com.company.wsflowable.workflow.action;

import org.flowable.task.api.Task;

/**
 * 操作执行上下文：只携带引擎任务与原始操作参数，不依赖 api 层。
 */
public class TaskActionContext {

    private final Task task;
    private final String operatorId;
    private final String comment;
    private final String targetActivityId;
    private final String targetUserId;

    public TaskActionContext(Task task, String operatorId, String comment,
                             String targetActivityId, String targetUserId) {
        this.task = task;
        this.operatorId = operatorId;
        this.comment = comment;
        this.targetActivityId = targetActivityId;
        this.targetUserId = targetUserId;
    }

    public Task getTask() {
        return task;
    }

    public String getOperatorId() {
        return operatorId;
    }

    public String getComment() {
        return comment;
    }

    public String getTargetActivityId() {
        return targetActivityId;
    }

    public String getTargetUserId() {
        return targetUserId;
    }
}
