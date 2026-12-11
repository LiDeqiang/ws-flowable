package com.company.wsflowable.engine;

import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.consumer.ConsumerStatus;
import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.EventType;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流程事件监听器引擎测试（T042）：事件与状态变更同事务落发件箱。
 */
class ProcessEventListenerTest extends AbstractEngineTest {

    private static final String TENANT = "ck-listener-tenant";

    @Autowired
    private RuntimeService runtimeService;
    @Autowired
    private TaskService taskService;
    @Autowired
    private EventOutboxRepository outboxRepository;
    @Autowired
    private ConsumerRepository consumerRepository;

    private String deploymentId;

    @BeforeEach
    void setUp() {
        ConsumerEntity consumer = new ConsumerEntity();
        consumer.setConsumerKey(TENANT);
        consumer.setSecretCipher("cipher");
        consumer.setName("监听测试系统");
        consumer.setNotifyUrl("https://consumer.test/callbacks/ws-flowable");
        consumer.setStatus(ConsumerStatus.ENABLED);
        consumerRepository.save(consumer);

        deploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/multi-approval.bpmn20.xml")
                .tenantId(TENANT)
                .deploy().getId();
    }

    @AfterEach
    void tearDown() {
        repositoryService.deleteDeployment(deploymentId, true);
        consumerRepository.deleteAll();
        outboxRepository.deleteAll();
    }

    @Test
    void lifecycleEventsAreWrittenToOutbox() {
        String instanceId = runtimeService.createProcessInstanceBuilder()
                .processDefinitionKey("multi-approval")
                .tenantId(TENANT)
                .businessKey("BIZ-LISTENER-1")
                .start().getId();

        List<EventType> afterStart = typesOf(instanceId);
        assertTrue(afterStart.contains(EventType.INSTANCE_STARTED));
        assertTrue(afterStart.contains(EventType.TASK_CREATED));

        Task firstTask = taskService.createTaskQuery()
                .processInstanceId(instanceId).singleResult();
        taskService.complete(firstTask.getId());
        assertTrue(typesOf(instanceId).contains(EventType.TASK_COMPLETED));

        runtimeService.deleteProcessInstance(instanceId, "测试终止");
        List<EventType> afterTerminate = typesOf(instanceId);
        assertTrue(afterTerminate.contains(EventType.INSTANCE_TERMINATED));
    }

    private List<EventType> typesOf(String instanceId) {
        return outboxRepository.findAll().stream()
                .filter(e -> instanceId.equals(e.getProcessInstanceId()))
                .map(e -> e.getEventType())
                .collect(Collectors.toList());
    }
}
