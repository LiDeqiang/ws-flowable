package com.company.wsflowable.contract.dto.task;

import com.company.wsflowable.workflow.action.TaskAction;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * 标准办理操作请求，字段与 openapi.yaml 的 TaskActionRequest 一致。
 */
public class TaskActionRequest {

    @NotNull(message = "不能为空")
    private TaskAction action;

    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "长度不能超过 64")
    private String operatorId;

    @Size(max = 2000, message = "办理意见长度不能超过 2000")
    private String comment;

    /** 驳回目标节点（REJECT 时必填，取自 reject-targets）。 */
    private String targetActivityId;

    /** 转办接收人（TRANSFER 时必填）。 */
    private String targetUserId;

    public TaskAction getAction() {
        return action;
    }

    public void setAction(TaskAction action) {
        this.action = action;
    }

    public String getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(String operatorId) {
        this.operatorId = operatorId;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getTargetActivityId() {
        return targetActivityId;
    }

    public void setTargetActivityId(String targetActivityId) {
        this.targetActivityId = targetActivityId;
    }

    public String getTargetUserId() {
        return targetUserId;
    }

    public void setTargetUserId(String targetUserId) {
        this.targetUserId = targetUserId;
    }
}
