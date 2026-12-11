package com.company.wsflowable.notify;

import com.company.wsflowable.contract.dto.event.WorkflowEventPayload;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import com.company.wsflowable.domain.outbox.EventOutboxEntity;
import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.EventType;
import com.company.wsflowable.domain.outbox.OutboxStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 发件箱写入服务：与流程状态变更在同一事务内落事件记录（research R-06）。
 * 同事务保证"状态变了事件必在"，调度投递失败不影响流程办理本身。
 */
@Service
public class OutboxEventService {

    private final EventOutboxRepository outboxRepository;
    private final ConsumerRepository consumerRepository;
    private final ObjectMapper objectMapper;

    public OutboxEventService(EventOutboxRepository outboxRepository,
                              ConsumerRepository consumerRepository,
                              ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.consumerRepository = consumerRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * 同事务写入一条出站事件。
     *
     * @param tenantId 接入方标识（即 consumerKey）
     * @param eventType 事件类型
     * @param payload   已组装的事件载荷
     */
    @Transactional
    public void record(String tenantId, EventType eventType, WorkflowEventPayload payload) {
        ConsumerEntity consumer = consumerRepository.findByConsumerKey(tenantId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.INTERNAL_ERROR, "发件箱找不到接入方：" + tenantId));
        payload.setEventId("evt-" + UUID.randomUUID());
        payload.setEventType(eventType.name());
        if (payload.getOccurredAt() == null) {
            payload.setOccurredAt(LocalDateTime.now());
        }

        EventOutboxEntity entity = new EventOutboxEntity();
        entity.setEventId(payload.getEventId());
        entity.setConsumerId(consumer.getId());
        entity.setProcessInstanceId(payload.getInstanceId());
        entity.setBizNo(payload.getBizNo());
        entity.setEventType(eventType);
        entity.setPayload(toJson(payload));
        entity.setStatus(OutboxStatus.PENDING);
        outboxRepository.save(entity);
    }

    private String toJson(WorkflowEventPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "事件载荷序列化失败", ex);
        }
    }
}
