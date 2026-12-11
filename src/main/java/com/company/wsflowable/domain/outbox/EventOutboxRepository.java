package com.company.wsflowable.domain.outbox;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 发件箱仓储。调度投递只经这里取待发事件，不提供物理删除方法。
 */
public interface EventOutboxRepository extends JpaRepository<EventOutboxEntity, Long> {

    /**
     * 按事件 id 查找，供人工重放端点使用。
     *
     * @param eventId 事件唯一标识
     * @return 事件记录
     */
    Optional<EventOutboxEntity> findByEventId(String eventId);

    /**
     * 锁定式拉取到达投递时间的待发/重试事件，供调度器分页处理。
     *
     * @param now      当前时间
     * @param pageable 分页
     * @return 待投递事件分页
     */
    @Query("select e from EventOutboxEntity e "
            + "where e.status in (com.company.wsflowable.domain.outbox.OutboxStatus.PENDING, "
            + "com.company.wsflowable.domain.outbox.OutboxStatus.RETRYING) "
            + "and (e.nextRetryAt is null or e.nextRetryAt <= :now) "
            + "order by e.id asc")
    Page<EventOutboxEntity> findDueEvents(@Param("now") LocalDateTime now, Pageable pageable);

    /**
     * 投递成功后原子更新状态与送达时间。
     *
     * @param eventId     事件 id
     * @param deliveredAt 送达时间
     * @return 更新行数
     */
    @Modifying
    @Query("update EventOutboxEntity e set e.status = com.company.wsflowable.domain.outbox.OutboxStatus.DELIVERED, "
            + "e.deliveredAt = :deliveredAt where e.eventId = :eventId")
    int markDelivered(@Param("eventId") String eventId,
                      @Param("deliveredAt") LocalDateTime deliveredAt);

    /**
     * 删除已送达且送达时间早于指定时刻的发件箱记录（data-model.md §7，90 天保留）。
     * 只删除 DELIVERED 状态，待处理/重试/人工重放记录一律保留。
     *
     * @param status       目标状态
     * @param deliveredBefore 送达时间上限
     * @return 删除行数
     */
    @Modifying
    @Query("delete from EventOutboxEntity e where e.status = :status "
            + "and e.deliveredAt < :deliveredBefore")
    int deleteDeliveredBefore(@Param("status") OutboxStatus status,
                              @Param("deliveredBefore") LocalDateTime deliveredBefore);
}
