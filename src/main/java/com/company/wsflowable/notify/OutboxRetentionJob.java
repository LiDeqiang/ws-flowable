package com.company.wsflowable.notify;

import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.OutboxStatus;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 发件箱保留期清理作业（data-model.md §7）。
 *
 * <p>每天清理一次已送达且超过保留期（默认 90 天）的事件；未送达、重试中、待人工
 * 重放的记录永不清理，审计表也完全不受本作业影响。</p>
 */
@Component
public class OutboxRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(OutboxRetentionJob.class);

    private final EventOutboxRepository outboxRepository;
    private final MeterRegistry meterRegistry;
    private final int retentionDays;

    public OutboxRetentionJob(EventOutboxRepository outboxRepository,
                              MeterRegistry meterRegistry,
                              @Value("${wsflowable.notify.retention-days:90}") int retentionDays) {
        this.outboxRepository = outboxRepository;
        this.meterRegistry = meterRegistry;
        this.retentionDays = retentionDays;
    }

    /**
     * 每天凌晨执行一次送达事件清理。
     */
    @Scheduled(cron = "${wsflowable.notify.retention-cron:0 0 3 * * ?}")
    @Transactional
    public void cleanup() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(retentionDays);
        int deleted = outboxRepository.deleteDeliveredBefore(OutboxStatus.DELIVERED, threshold);
        if (deleted > 0) {
            log.info("发件箱清理完成，删除 {} 条已送达超过 {} 天的事件", deleted, retentionDays);
            meterRegistry.counter("pwf.outbox.retention.deleted")
                    .increment(deleted);
        }
    }
}
