package com.company.wsflowable.domain.defstate;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * 流程定义启用/停用治理状态，对应表 {@code pwf_process_def_state}。
 *
 * <p>Flowable 引擎无"停用定义但保留在途实例"的原生状态，故以平台表承载；
 * 停用只阻止新发起，在途实例继续按原版本执行（FR-016）。</p>
 */
@Entity
@Table(
        name = "pwf_process_def_state",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_def_tenant",
                columnNames = {"process_def_key", "tenant_id"}
        )
)
public class ProcessDefStateEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "process_def_key", length = 64, nullable = false)
    private String processDefKey;

    /** 接入方标识；公共定义使用平台统一租户。 */
    @Column(name = "tenant_id", length = 64, nullable = false)
    private String tenantId;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;

    @Column(name = "updated_by", length = 64, nullable = false)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @javax.persistence.PrePersist
    void onCreate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getProcessDefKey() {
        return processDefKey;
    }

    public void setProcessDefKey(String processDefKey) {
        this.processDefKey = processDefKey;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
