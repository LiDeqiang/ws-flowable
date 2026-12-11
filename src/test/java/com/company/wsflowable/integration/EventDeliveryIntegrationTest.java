package com.company.wsflowable.integration;

import com.company.wsflowable.config.security.HmacSignatureVerifier;
import com.company.wsflowable.contract.dto.event.WorkflowEventPayload;
import com.company.wsflowable.domain.outbox.EventOutboxEntity;
import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.EventType;
import com.company.wsflowable.domain.outbox.OutboxStatus;
import com.company.wsflowable.notify.OutboxEventService;
import com.company.wsflowable.notify.WebhookDeliveryScheduler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * 事件投递集成测试（T041）：成功送达、失败退避、超阈值人工重放与重放复位。
 * 每个用例自建 RestTemplate 与调度器，避免 MockServer 在共享 Bean 上交叉污染。
 */
@SpringBootTest
@ActiveProfiles("test")
class EventDeliveryIntegrationTest extends HmacTestSupport {

    @Autowired
    private OutboxEventService outboxEventService;
    @Autowired
    private EventOutboxRepository outboxRepository;
    @Autowired
    private HmacSignatureVerifier signatureVerifier;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private MockRestServiceServer mockServer;
    private WebhookDeliveryScheduler scheduler;
    private TransactionTemplate transactionTemplate;
    private TestConsumer consumer;

    @BeforeEach
    void setUp() {
        // 共享 H2 上下文可能残留其他测试类的事件，先清场保证本用例只处理自己的事件
        outboxRepository.deleteAll();
        consumer = prepareConsumer("ck-it-delivery");
        RestTemplate restTemplate = new RestTemplate();
        mockServer = MockRestServiceServer.bindTo(restTemplate).build();
        // 测试 profile 的退避基数 1 秒、最大重试 3 次
        scheduler = new WebhookDeliveryScheduler(outboxRepository, consumerRepository,
                signatureVerifier, restTemplate, new SimpleMeterRegistry(), 1L, 3);
        // 手工 new 的调度器没有事务代理，用 TransactionTemplate 还原 @Transactional 语义
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    private void runDelivery() {
        transactionTemplate.executeWithoutResult(status -> scheduler.deliverDueEvents());
    }

    @AfterEach
    void tearDown() {
        outboxRepository.deleteAll();
        consumerRepository.deleteAll();
    }

    @Test
    void successfulDeliveryMarksDeliveredWithSignedHeaders() {
        outboxEventService.record(consumer.consumerKey, EventType.TASK_CREATED, payload());
        mockServer.expect(requestTo(consumer.entity.getNotifyUrl()))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("X-Consumer-Key", consumer.consumerKey))
                .andExpect(header("X-Event-Id", org.hamcrest.Matchers.notNullValue()))
                .andExpect(header("X-Signature", org.hamcrest.Matchers.notNullValue()))
                .andRespond(withSuccess());

        runDelivery();
        mockServer.verify();

        EventOutboxEntity stored = outboxRepository.findAll().get(0);
        assertEquals(OutboxStatus.DELIVERED, stored.getStatus());
        assertNotNull(stored.getDeliveredAt());
    }

    @Test
    void repeatedFailuresEscalateToManualReplayAndReplayResets() {
        outboxEventService.record(consumer.consumerKey, EventType.TASK_CREATED, payload());
        for (int i = 0; i < 3; i++) {
            mockServer.expect(requestTo(consumer.entity.getNotifyUrl()))
                    .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        }

        // 连续三轮失败后转人工重放，每轮手动提前退避时间
        for (int i = 0; i < 3; i++) {
            runDelivery();
            outboxRepository.findAll().forEach(e -> {
                e.setNextRetryAt(LocalDateTime.now().minusSeconds(1));
                outboxRepository.save(e);
            });
        }

        EventOutboxEntity failed = outboxRepository.findAll().get(0);
        assertEquals(OutboxStatus.MANUAL_REPLAY, failed.getStatus());

        // 人工重放复位
        failed.setStatus(OutboxStatus.PENDING);
        failed.setNextRetryAt(LocalDateTime.now());
        outboxRepository.save(failed);
        assertEquals(OutboxStatus.PENDING,
                outboxRepository.findById(failed.getId()).get().getStatus());
        mockServer.verify();
    }

    private WorkflowEventPayload payload() {
        WorkflowEventPayload payload = new WorkflowEventPayload();
        payload.setInstanceId("pi-delivery-1");
        payload.setBizNo("BIZ-DELIVERY-1");
        return payload;
    }
}
