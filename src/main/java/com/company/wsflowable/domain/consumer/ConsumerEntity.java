package com.company.wsflowable.domain.consumer;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.PreUpdate;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * 流程接入方（业务系统）登记实体，对应表 {@code pwf_consumer}。
 *
 * <p>字段长度与可空约束以 data-model.md §2.1 与 V2 迁移脚本为权威来源；
 * 凭证只存哈希，严禁明文落库或写入日志。</p>
 */
@Entity
@Table(name = "pwf_consumer")
public class ConsumerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 接入标识，全局唯一，同时作为 Flowable 引擎的 tenantId。 */
    @Column(name = "consumer_key", length = 64, nullable = false, unique = true)
    private String consumerKey;

    /** AES-GCM 加密后的接入方密钥（长度 256），明文仅在注册时返回一次。 */
    @Column(name = "secret_cipher", length = 256, nullable = false)
    private String secretCipher;

    @Column(name = "name", length = 128, nullable = false)
    private String name;

    /** 事件 Webhook 接收地址，必须为 https。 */
    @Column(name = "notify_url", length = 256, nullable = false)
    private String notifyUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private ConsumerStatus status = ConsumerStatus.ENABLED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** 持久化前填充时间戳，保证 H2 测试与 MySQL 默认值行为一致。 */
    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getConsumerKey() {
        return consumerKey;
    }

    public void setConsumerKey(String consumerKey) {
        this.consumerKey = consumerKey;
    }

    public String getSecretCipher() {
        return secretCipher;
    }

    public void setSecretCipher(String secretCipher) {
        this.secretCipher = secretCipher;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNotifyUrl() {
        return notifyUrl;
    }

    public void setNotifyUrl(String notifyUrl) {
        this.notifyUrl = notifyUrl;
    }

    public ConsumerStatus getStatus() {
        return status;
    }

    public void setStatus(ConsumerStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
