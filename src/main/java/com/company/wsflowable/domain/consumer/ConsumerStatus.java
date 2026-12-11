package com.company.wsflowable.domain.consumer;

/**
 * 接入方状态。停用后认证过滤器拒绝其一切调用（FR-001/002）。
 */
public enum ConsumerStatus {
    /** 启用：可正常发起流程与接收事件。 */
    ENABLED,
    /** 停用：凭证立即失效。 */
    DISABLED
}
