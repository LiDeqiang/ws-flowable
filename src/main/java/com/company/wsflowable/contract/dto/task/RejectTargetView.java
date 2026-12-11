package com.company.wsflowable.contract.dto.task;

/**
 * 可驳回历史节点视图。
 */
public class RejectTargetView {

    private final String activityId;
    private final String activityName;

    public RejectTargetView(String activityId, String activityName) {
        this.activityId = activityId;
        this.activityName = activityName;
    }

    public String getActivityId() {
        return activityId;
    }

    public String getActivityName() {
        return activityName;
    }
}
