package com.company.wsflowable.config.security;

/**
 * 通过认证后的接入方上下文，不可变。tenantId 与 consumerKey 相同（research R-01）。
 */
public final class ConsumerContext {

    private final Long consumerId;
    private final String consumerKey;
    private final String tenantId;

    public ConsumerContext(Long consumerId, String consumerKey) {
        this.consumerId = consumerId;
        this.consumerKey = consumerKey;
        this.tenantId = consumerKey;
    }

    public Long getConsumerId() {
        return consumerId;
    }

    public String getConsumerKey() {
        return consumerKey;
    }

    public String getTenantId() {
        return tenantId;
    }
}
