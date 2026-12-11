package com.company.wsflowable.application;

import com.company.wsflowable.domain.instance.InstanceBizEntity;
import com.company.wsflowable.domain.instance.InstanceBizRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 发起幂等服务（FR-005，research R-05）。
 *
 * <p>幂等正确性由数据库唯一键 {@code (consumer_id, biz_no)} 兜底：并发重复提交时
 * 一个事务插入成功，其余事务命中唯一键冲突并回读既有实例 id，调用方据此返回
 * 同一实例而非新建。</p>
 */
@Service
public class IdempotencyService {

    private final InstanceBizRepository instanceBizRepository;

    public IdempotencyService(InstanceBizRepository instanceBizRepository) {
        this.instanceBizRepository = instanceBizRepository;
    }

    /**
     * 查找接入方下某业务单据的既有实例映射。
     *
     * @param consumerId 接入方 id
     * @param bizNo      业务单据标识
     * @return 映射记录
     */
    public Optional<InstanceBizEntity> findExisting(Long consumerId, String bizNo) {
        return instanceBizRepository.findByConsumerIdAndBizNo(consumerId, bizNo);
    }

    /**
     * 保存实例映射；唯一键冲突时回读并返回既有记录，不向上抛异常。
     *
     * @param entity 待保存映射
     * @return 生效中的映射（可能是并发事务先写入的既有记录）
     */
    public InstanceBizEntity saveOrGetExisting(InstanceBizEntity entity) {
        try {
            return instanceBizRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            return instanceBizRepository
                    .findByConsumerIdAndBizNo(entity.getConsumerId(), entity.getBizNo())
                    .orElseThrow(() -> ex);
        }
    }
}
