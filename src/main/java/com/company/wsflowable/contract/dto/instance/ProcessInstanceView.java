package com.company.wsflowable.contract.dto.instance;

/**
 * 流程实例视图，字段与 openapi.yaml 的 ProcessInstanceView 一致；不暴露任何引擎实体。
 */
public class ProcessInstanceView {

    private String instanceId;
    private String bizNo;
    private String processDefKey;
    private Integer processDefVersion;
    /** RUNNING / COMPLETED / TERMINATED / SUSPENDED。 */
    private String status;
    private String currentActivity;
    private String startedAt;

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

    public String getProcessDefKey() {
        return processDefKey;
    }

    public void setProcessDefKey(String processDefKey) {
        this.processDefKey = processDefKey;
    }

    public Integer getProcessDefVersion() {
        return processDefVersion;
    }

    public void setProcessDefVersion(Integer processDefVersion) {
        this.processDefVersion = processDefVersion;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCurrentActivity() {
        return currentActivity;
    }

    public void setCurrentActivity(String currentActivity) {
        this.currentActivity = currentActivity;
    }

    public String getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(String startedAt) {
        this.startedAt = startedAt;
    }
}
