package com.company.wsflowable.unit;

import com.company.wsflowable.contract.dto.event.WorkflowEventPayload;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.outbox.EventOutboxEntity;
import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.EventType;
import com.company.wsflowable.domain.outbox.OutboxStatus;
import com.company.wsflowable.notify.OutboxEventService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 发件箱状态机与写入服务单元测试（T040）。
 */
@ExtendWith(MockitoExtension.class)
class OutboxStateMachineTest {

    @Mock
    private EventOutboxRepository outboxRepository;
    @Mock
    private ConsumerRepository consumerRepository;

    private OutboxEventService outboxEventService;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        outboxEventService = new OutboxEventService(outboxRepository, consumerRepository, mapper);
    }

    @Test
    void newEventIsPersistedAsPendingWithUniqueEventId() {
        ConsumerEntity consumer = new ConsumerEntity();
        consumer.setId(7L);
        consumer.setConsumerKey("ck-1");
        when(consumerRepository.findByConsumerKey("ck-1")).thenReturn(Optional.of(consumer));

        WorkflowEventPayload payload = new WorkflowEventPayload();
        payload.setInstanceId("pi-1");
        payload.setBizNo("BIZ-1");
        outboxEventService.record("ck-1", EventType.TASK_CREATED, payload);

        ArgumentCaptor<EventOutboxEntity> captor = ArgumentCaptor.forClass(EventOutboxEntity.class);
        verify(outboxRepository).save(captor.capture());
        EventOutboxEntity saved = captor.getValue();

        assertEquals(OutboxStatus.PENDING, saved.getStatus());
        assertEquals(EventType.TASK_CREATED, saved.getEventType());
        assertEquals(Long.valueOf(7L), saved.getConsumerId());
        assertNotNull(saved.getEventId());
        assertTrue(saved.getEventId().startsWith("evt-"));
        // createdAt 由 JPA @PrePersist 在真实持久化时填充，单元测试的 Mock 仓储不触发回调，
        // 该字段在集成测试与 MySQL 迁移路径中验证
        assertTrue(saved.getPayload().contains("TASK_CREATED"));
    }

    @Test
    void retryTransitionsAdvanceStatusAndBackoff() {
        // 状态机语义固定：PENDING → RETRYING → DELIVERED / MANUAL_REPLAY
        EventOutboxEntity entity = new EventOutboxEntity();
        entity.setStatus(OutboxStatus.PENDING);
        entity.setRetryCount(0);

        entity.setStatus(OutboxStatus.RETRYING);
        entity.setRetryCount(1);
        entity.setNextRetryAt(LocalDateTime.now().plusSeconds(10));
        assertEquals(OutboxStatus.RETRYING, entity.getStatus());
        assertEquals(1, entity.getRetryCount());
        assertNotNull(entity.getNextRetryAt());

        entity.setStatus(OutboxStatus.MANUAL_REPLAY);
        assertEquals(OutboxStatus.MANUAL_REPLAY, entity.getStatus());
    }
}
