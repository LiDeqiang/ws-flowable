package com.company.wsflowable.notify;

import com.company.wsflowable.config.security.HmacSignatureVerifier;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.outbox.EventOutboxEntity;
import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.OutboxStatus;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import javax.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/**
 * 发件箱投递调度器（FR-012，research R-06）。
 *
 * <p>固定延迟扫描到期事件，按指数退避重试；超过上限转 MANUAL_REPLAY 并累加告警
 * 计数。重复投递由接入方按 eventId 幂等去重，多实例部署下的重复发送不产生副作用。</p>
 */
@Component
public class WebhookDeliveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryScheduler.class);
    private static final int PAGE_SIZE = 50;

    private final EventOutboxRepository outboxRepository;
    private final ConsumerRepository consumerRepository;
    private final HmacSignatureVerifier signatureVerifier;
    private final RestTemplate restTemplate;
    private final MeterRegistry meterRegistry;
    private final long backoffBaseSeconds;
    private final int maxRetry;

    public WebhookDeliveryScheduler(EventOutboxRepository outboxRepository,
                                    ConsumerRepository consumerRepository,
                                    HmacSignatureVerifier signatureVerifier,
                                    RestTemplate restTemplate,
                                    MeterRegistry meterRegistry,
                                    @Value("${wsflowable.notify.backoff-base-seconds:10}") long backoffBaseSeconds,
                                    @Value("${wsflowable.notify.max-retry:8}") int maxRetry) {
        this.outboxRepository = outboxRepository;
        this.consumerRepository = consumerRepository;
        this.signatureVerifier = signatureVerifier;
        this.meterRegistry = meterRegistry;
        this.backoffBaseSeconds = backoffBaseSeconds;
        this.maxRetry = maxRetry;
        this.restTemplate = restTemplate;
    }

    /**
     * 周期扫描并投递到期事件。
     */
    @Scheduled(fixedDelayString = "${wsflowable.notify.scan-interval-ms:5000}")
    @Transactional
    public void deliverDueEvents() {
        Page<EventOutboxEntity> page = outboxRepository.findDueEvents(
                LocalDateTime.now(), PageRequest.of(0, PAGE_SIZE));
        for (EventOutboxEntity event : page.getContent()) {
            deliverOne(event);
        }
    }

    private void deliverOne(EventOutboxEntity event) {
        ConsumerEntity consumer = consumerRepository.findById(event.getConsumerId()).orElse(null);
        if (consumer == null) {
            // 接入方被删除等异常情况：转人工重放，保留事件不丢失
            markManualReplay(event, "接入方不存在");
            return;
        }
        try {
            byte[] body = event.getPayload().getBytes(StandardCharsets.UTF_8);
            String timestamp = String.valueOf(System.currentTimeMillis() / 1000L);
            String path = pathOf(consumer.getNotifyUrl());
            String signature = signatureVerifier.sign(
                    consumer.getConsumerKey(), timestamp, "POST", path, body);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Event-Id", event.getEventId());
            headers.set("X-Consumer-Key", consumer.getConsumerKey());
            headers.set("X-Timestamp", timestamp);
            headers.set("X-Signature", signature);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    consumer.getNotifyUrl(), new HttpEntity<>(body, headers), String.class);
            if (response.getStatusCode().is2xxSuccessful()) {
                outboxRepository.markDelivered(event.getEventId(), LocalDateTime.now());
                counter("delivered").increment();
            } else {
                registerFailure(event, "HTTP " + response.getStatusCodeValue());
            }
        } catch (RestClientException ex) {
            registerFailure(event, ex.getMessage());
        }
    }

    private void registerFailure(EventOutboxEntity event, String error) {
        int nextRetry = event.getRetryCount() + 1;
        event.setRetryCount(nextRetry);
        event.setLastError(truncate(error));
        if (nextRetry >= maxRetry) {
            markManualReplay(event, error);
            return;
        }
        event.setStatus(OutboxStatus.RETRYING);
        event.setNextRetryAt(LocalDateTime.now().plusSeconds(
                backoffBaseSeconds * (1L << Math.min(nextRetry, 20))));
        outboxRepository.save(event);
        counter("retrying").increment();
        log.warn("事件 {} 投递失败，第 {} 次重试", event.getEventId(), nextRetry);
    }

    private void markManualReplay(EventOutboxEntity event, String error) {
        event.setStatus(OutboxStatus.MANUAL_REPLAY);
        event.setLastError(truncate(error));
        outboxRepository.save(event);
        counter("manual_replay").increment();
        log.error("事件 {} 转入人工重放：{}", event.getEventId(), error);
    }

    private Counter counter(String result) {
        return meterRegistry.counter("pwf.outbox.delivery", "result", result);
    }

    private String pathOf(String notifyUrl) {
        int schemeEnd = notifyUrl.indexOf("://");
        int pathStart = notifyUrl.indexOf('/', schemeEnd + 3);
        return pathStart < 0 ? "/" : notifyUrl.substring(pathStart);
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() > 1900 ? text.substring(0, 1900) : text;
    }
}
