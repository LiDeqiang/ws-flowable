package com.company.wsflowable.contract.dto.task;

import java.util.List;

/**
 * 任务视图，字段与 openapi.yaml 的 TaskView 一致。
 */
public class TaskView {

    private String taskId;
    private String instanceId;
    private String bizNo;
    private String activityName;
    private String assignee;
    private List<String> candidateGroups;
    /** 当前节点启用的标准操作（TaskAction 枚举名）。 */
    private List<String> enabledActions;
    private String createdAt;

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    public String getBizNo() {
        return bizNo;
    }

    public void setBizNo(String bizNo) {
        this.bizNo = bizNo;
    }

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getAssignee() {
        return assignee;
    }

    public void setAssignee(String assignee) {
        this.assignee = assignee;
    }

    public List<String> getCandidateGroups() {
        return candidateGroups;
    }

    public void setCandidateGroups(List<String> candidateGroups) {
        this.candidateGroups = candidateGroups;
    }

    public List<String> getEnabledActions() {
        return enabledActions;
    }

    public void setEnabledActions(List<String> enabledActions) {
        this.enabledActions = enabledActions;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
