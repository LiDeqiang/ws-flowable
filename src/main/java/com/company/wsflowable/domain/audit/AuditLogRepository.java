package com.company.wsflowable.domain.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * 审计仓储：只追加、只检索。继承 {@link JpaSpecificationExecutor} 支撑
 * 按实例 id、业务单据标识、操作人三维动态过滤（FR-023），不暴露删除能力。
 */
public interface AuditLogRepository
        extends JpaRepository<AuditLogEntity, Long>, JpaSpecificationExecutor<AuditLogEntity> {

    /**
     * 按流程实例 id 分页检索审计记录。
     *
     * @param processInstanceId 实例 id
     * @param pageable          分页
     * @return 审计记录分页
     */
    Page<AuditLogEntity> findByProcessInstanceId(String processInstanceId, Pageable pageable);
}
