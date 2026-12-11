package com.company.wsflowable.domain.outbox;

/**
 * 流程事件类型，共八值，与 data-model.md §2.3、event-webhook.yaml 枚举严格一致。
 */
public enum EventType {
    /** 流程实例启动。 */
    INSTANCE_STARTED,
    /** 节点流转。 */
    ACTIVITY_CHANGED,
    /** 任务生成。 */
    TASK_CREATED,
    /** 任务取消（实例终止、上游变化等）。 */
    TASK_CANCELLED,
    /** 任务完成。 */
    TASK_COMPLETED,
    /** 流程正常结束。 */
    INSTANCE_COMPLETED,
    /** 流程被终止。 */
    INSTANCE_TERMINATED,
    /** 孤儿任务告警（面向所属接入方；管理员告警另走审计与指标通道，FR-029）。 */
    TASK_ORPHANED
}
