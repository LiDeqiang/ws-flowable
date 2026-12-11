package com.company.wsflowable.unit;

import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.OutboxStatus;
import com.company.wsflowable.notify.OutboxRetentionJob;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * 发件箱保留期作业单元测试（T060）：只清理已送达且超期的记录。
 */
@ExtendWith(MockitoExtension.class)
class OutboxRetentionJobTest {

    @Mock
    private EventOutboxRepository outboxRepository;

    @Test
    void cleanupOnlyDeletesDeliveredRecordsBeyond90Days() {
        LocalDateTime now = LocalDateTime.now();
        OutboxRetentionJob job = new OutboxRetentionJob(
                outboxRepository, new SimpleMeterRegistry(), 90);
        job.cleanup();

        verify(outboxRepository).deleteDeliveredBefore(
                eq(OutboxStatus.DELIVERED),
                org.mockito.ArgumentMatchers.argThat(threshold ->
                        threshold.isAfter(now.minusDays(91)) && threshold.isBefore(now.minusDays(89))));
    }
}
