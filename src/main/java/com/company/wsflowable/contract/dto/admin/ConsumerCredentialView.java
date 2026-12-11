package com.company.wsflowable.contract.dto.admin;

/**
 * 接入方注册成功后的一次性凭证响应。明文密钥只在本次响应出现，平台不再保留明文。
 */
public class ConsumerCredentialView {

    private final String consumerKey;
    private final String consumerSecret;

    public ConsumerCredentialView(String consumerKey, String consumerSecret) {
        this.consumerKey = consumerKey;
        this.consumerSecret = consumerSecret;
    }

    public String getConsumerKey() {
        return consumerKey;
    }

    public String getConsumerSecret() {
        return consumerSecret;
    }
}
