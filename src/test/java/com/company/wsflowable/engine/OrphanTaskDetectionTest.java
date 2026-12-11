package com.company.wsflowable.engine;

import com.company.wsflowable.domain.audit.AuditLogRepository;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.consumer.ConsumerStatus;
import com.company.wsflowable.domain.outbox.EventOutboxRepository;
import com.company.wsflowable.domain.outbox.EventType;
import com.company.wsflowable.workflow.engine.OrphanTaskDetectionJob;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 孤儿任务检测引擎测试（T048a，FR-029）。
 */
class OrphanTaskDetectionTest extends AbstractEngineTest {

    private static final String TENANT = "ck-orphan-tenant";

    @Autowired
    private RuntimeService runtimeService;
    @Autowired
    private TaskService taskService;
    @Autowired
    private OrphanTaskDetectionJob detectionJob;
    @Autowired
    private EventOutboxRepository outboxRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private ConsumerRepository consumerRepository;

    private String deploymentId;

    @BeforeEach
    void setUp() {
        ConsumerEntity consumer = new ConsumerEntity();
        consumer.setConsumerKey(TENANT);
        consumer.setSecretCipher("cipher");
        consumer.setName("孤儿测试系统");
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
        auditLogRepository.deleteAll();
    }

    @Test
    void orphanTaskRaisesAlertWithoutChangingProcessState() {
        String instanceId = runtimeService.createProcessInstanceBuilder()
                .processDefinitionKey("multi-approval")
                .tenantId(TENANT)
                .businessKey("BIZ-ORPHAN-1")
                .start().getId();
        Task task = taskService.createTaskQuery()
                .processInstanceId(instanceId).singleResult();

        // 正常任务（有候选组）不应误报
        detectionJob.scan();
        assertFalse(outboxRepository.findAll().stream()
                .anyMatch(e -> e.getEventType() == EventType.TASK_ORPHANED));

        // 移除全部候选人，制造孤儿任务
        taskService.deleteCandidateGroup(task.getId(), "manager");
        detectionJob.scan();

        assertTrue(outboxRepository.findAll().stream()
                .anyMatch(e -> e.getEventType() == EventType.TASK_ORPHANED
                        && instanceId.equals(e.getProcessInstanceId())));
        assertTrue(auditLogRepository.findAll().stream()
                .anyMatch(a -> "TASK_ORPHANED".equals(a.getAction())));

        // 流程状态不变：任务仍停留在原节点
        Task stillThere = taskService.createTaskQuery().taskId(task.getId()).singleResult();
        assertEquals(task.getTaskDefinitionKey(), stillThere.getTaskDefinitionKey());
    }
}
