package com.company.wsflowable.domain.instance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 实例幂等映射仓储。
 */
public interface InstanceBizRepository extends JpaRepository<InstanceBizEntity, Long> {

    /**
     * 按接入方与业务单据标识查找既有实例映射，支撑幂等发起与按单据查询（FR-005/006）。
     *
     * @param consumerId 接入方内部主键
     * @param bizNo      业务单据标识
     * @return 映射记录（可能不存在）
     */
    Optional<InstanceBizEntity> findByConsumerIdAndBizNo(Long consumerId, String bizNo);

    /**
     * 按流程实例 id 反查映射，供轨迹、终止等场景定位接入方归属。
     *
     * @param processInstanceId 流程实例 id
     * @return 映射记录（可能不存在）
     */
    Optional<InstanceBizEntity> findByProcessInstanceId(String processInstanceId);

    /**
     * 查询接入方名下全部实例映射，供审计检索做租户隔离。
     *
     * @param consumerId 接入方 id
     * @return 映射列表
     */
    List<InstanceBizEntity> findByConsumerId(Long consumerId);
}
