package com.company.wsflowable.notify;

import com.company.wsflowable.contract.dto.event.WorkflowEventPayload;
import com.company.wsflowable.domain.outbox.EventType;
import com.company.wsflowable.workflow.listener.ProcessEventSink;
import org.springframework.stereotype.Component;

/**
 * 流程事件下沉的发件箱实现：把 workflow 包产生的事件写入事务发件箱。
 */
@Component
public class OutboxProcessEventSink implements ProcessEventSink {

    private final OutboxEventService outboxEventService;

    public OutboxProcessEventSink(OutboxEventService outboxEventService) {
        this.outboxEventService = outboxEventService;
    }

    @Override
    public void emit(String tenantId, EventType eventType, WorkflowEventPayload payload) {
        outboxEventService.record(tenantId, eventType, payload);
    }
}
