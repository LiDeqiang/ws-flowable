package com.company.wsflowable.application;

import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import com.company.wsflowable.domain.outbox.EventOutboxEntity;
import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.OutboxStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 事件人工重放应用服务：控制器不直接触碰仓储（架构规则）。
 */
@Service
public class EventReplayService {

    private final EventOutboxRepository outboxRepository;

    public EventReplayService(EventOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    /**
     * 将失败事件重置为待投递。
     *
     * @param eventId 事件 id
     */
    @Transactional
    public void replay(String eventId) {
        EventOutboxEntity event = outboxRepository.findByEventId(eventId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "事件不存在：" + eventId));
        event.setStatus(OutboxStatus.PENDING);
        event.setNextRetryAt(LocalDateTime.now());
        outboxRepository.save(event);
    }
}
