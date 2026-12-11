package com.company.wsflowable.audit;

import com.company.wsflowable.domain.audit.AuditLogEntity;
import com.company.wsflowable.domain.audit.AuditLogRepository;
import com.company.wsflowable.domain.instance.InstanceBizEntity;
import com.company.wsflowable.domain.instance.InstanceBizRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 只追加审计服务（FR-022/023）。
 *
 * <p>仅提供记录与检索能力，类中不存在更新、删除方法；三维动态过滤经
 * JPA Specification 在查询期组合，强制接入方隔离条件由调用方传入。</p>
 */
@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final InstanceBizRepository instanceBizRepository;

    public AuditService(AuditLogRepository auditLogRepository,
                        InstanceBizRepository instanceBizRepository) {
        this.auditLogRepository = auditLogRepository;
        this.instanceBizRepository = instanceBizRepository;
    }

    /**
     * 追加一条审计记录，与业务操作在同一事务内提交。
     *
     * @param processInstanceId 流程实例 id
     * @param bizNo             业务单据标识
     * @param operatorId        操作人（参与者或接入方）
     * @param action            标准操作枚举值或管理动作（长度不超过 32）
     * @param detailJson        操作内容快照 JSON，可为 null
     */
    @Transactional
    public void record(String processInstanceId, String bizNo, String operatorId,
                       String action, String detailJson) {
        AuditLogEntity entity = new AuditLogEntity();
        entity.setProcessInstanceId(processInstanceId);
        entity.setBizNo(bizNo);
        entity.setOperatorId(operatorId);
        entity.setAction(action);
        entity.setDetail(detailJson);
        entity.setOccurredAt(LocalDateTime.now());
        auditLogRepository.save(entity);
    }

    /**
     * 按实例 id、业务单据标识、操作人三维组合检索（空条件忽略），并强制接入方隔离：
     * 只返回当前接入方名下实例的审计记录（FR-003）。
     *
     * @param consumerId 当前接入方 id
     * @param instanceId 实例 id，可空
     * @param bizNo      业务单据标识，可空
     * @param operatorId 操作人，可空
     * @param pageable   分页
     * @return 审计记录分页
     */
    @Transactional(readOnly = true)
    public Page<AuditLogEntity> query(Long consumerId, String instanceId, String bizNo,
                                      String operatorId, Pageable pageable) {
        List<String> ownedInstanceIds = instanceBizRepository.findByConsumerId(consumerId).stream()
                .map(InstanceBizEntity::getProcessInstanceId)
                .collect(Collectors.toList());
        Specification<AuditLogEntity> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // 租户隔离硬条件：接入方无任何实例时结果必然为空
            predicates.add(root.get("processInstanceId").in(
                    ownedInstanceIds.isEmpty() ? java.util.Collections.singletonList("__NONE__")
                            : ownedInstanceIds));
            if (hasText(instanceId)) {
                predicates.add(cb.equal(root.get("processInstanceId"), instanceId));
            }
            if (hasText(bizNo)) {
                predicates.add(cb.equal(root.get("bizNo"), bizNo));
            }
            if (hasText(operatorId)) {
                predicates.add(cb.equal(root.get("operatorId"), operatorId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return auditLogRepository.findAll(specification, pageable);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
