package com.company.wsflowable.domain.outbox;

/**
 * 发件箱事件投递状态机（data-model.md §6.3）。
 */
public enum OutboxStatus {
    /** 待投递。 */
    PENDING,
    /** 退避重试中。 */
    RETRYING,
    /** 已送达。 */
    DELIVERED,
    /** 超过重试上限，等待人工重放；记录不得物理删除。 */
    MANUAL_REPLAY
}
