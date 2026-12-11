package com.company.wsflowable.domain.instance;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * 业务单据与流程实例的幂等映射，对应表 {@code pwf_instance_biz}。
 *
 * <p>唯一键 {@code (consumer_id, biz_no)} 是发起幂等的最终兜底（research R-05），
 * 重复提交命中唯一键冲突时返回既有流程实例 id。</p>
 */
@Entity
@Table(
        name = "pwf_instance_biz",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_consumer_biz",
                columnNames = {"consumer_id", "biz_no"}
        )
)
public class InstanceBizEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "consumer_id", nullable = false)
    private Long consumerId;

    @Column(name = "biz_no", length = 128, nullable = false)
    private String bizNo;

    @Column(name = "process_instance_id", length = 64, nullable = false)
    private String processInstanceId;

    @Column(name = "process_def_key", length = 64, nullable = false)
    private String processDefKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @javax.persistence.PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getConsumerId() {
        return consumerId;
    }

    public void setConsumerId(Long consumerId) {
        this.consumerId = consumerId;
    }

    public String getBizNo() {
        return bizNo;
    }

    public void setBizNo(String bizNo) {
        this.bizNo = bizNo;
    }

    public String getProcessInstanceId() {
        return processInstanceId;
    }

    public void setProcessInstanceId(String processInstanceId) {
        this.processInstanceId = processInstanceId;
    }

    public String getProcessDefKey() {
        return processDefKey;
    }

    public void setProcessDefKey(String processDefKey) {
        this.processDefKey = processDefKey;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
