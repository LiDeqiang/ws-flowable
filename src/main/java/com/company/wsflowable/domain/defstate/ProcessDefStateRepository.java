package com.company.wsflowable.domain.defstate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 流程定义治理状态仓储。
 */
public interface ProcessDefStateRepository extends JpaRepository<ProcessDefStateEntity, Long> {

    /**
     * 按定义键与租户查找治理状态，发起流程前做停用校验。
     *
     * @param processDefKey 流程定义标识
     * @param tenantId      接入方标识
     * @return 治理状态；无记录视为默认启用
     */
    Optional<ProcessDefStateEntity> findByProcessDefKeyAndTenantId(String processDefKey, String tenantId);

    /**
     * 按定义键分页查询部署治理列表（管理端 GET /admin/process-definitions 的数据基础）。
     *
     * @param processDefKey 定义键，可为空表示不过滤
     * @param pageable      分页
     * @return 治理状态分页
     */
    Page<ProcessDefStateEntity> findByProcessDefKeyContaining(String processDefKey, Pageable pageable);

    /**
     * 按定义键与租户查找，不存在时返回 null（区别于 Optional 的语义糖）。
     *
     * @param processDefKey 定义键
     * @param tenantId      租户
     * @return 治理实体或 null
     */
    ProcessDefStateEntity findFirstByProcessDefKeyAndTenantId(String processDefKey, String tenantId);
}
