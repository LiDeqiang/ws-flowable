package com.company.wsflowable.engine;

import com.company.wsflowable.contract.dto.task.RejectTargetView;
import com.company.wsflowable.workflow.engine.RejectTargetService;
import com.company.wsflowable.workflow.engine.WithdrawSupport;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自由驳回与撤回引擎测试（T030，research R-04 已知约束的线性场景覆盖）。
 */
class RejectAndActionEngineTest extends AbstractEngineTest {

    private static final String TENANT = "ck-reject-tenant";

    @Autowired
    private RuntimeService runtimeService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private RejectTargetService rejectTargetService;

    @Autowired
    private WithdrawSupport withdrawSupport;

    private String deploymentId;
    private String instanceId;

    @BeforeEach
    void setUp() {
        createConsumer(TENANT);
        deploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/multi-approval.bpmn20.xml")
                .tenantId(TENANT)
                .deploy().getId();
        instanceId = runtimeService.createProcessInstanceBuilder()
                .processDefinitionKey("multi-approval")
                .tenantId(TENANT)
                .businessKey("BIZ-REJ-1")
                .start()
                .getId();
    }

    @AfterEach
    void tearDown() {
        repositoryService.deleteDeployment(deploymentId, true);
        cleanupPlatformTables();
    }

    @Test
    void firstNodeHasNoRejectTargets() {
        Task firstTask = currentTask();
        List<RejectTargetView> targets = rejectTargetService.calculateTargets(firstTask);
        assertTrue(targets.isEmpty(), "首个办理节点不应有驳回目标");
        assertFalse(rejectTargetService.isLegalTarget(firstTask, "firstReview"));
    }

    @Test
    void rejectToHistoricalNodeAndReApprove() {
        Task firstTask = currentTask();
        taskService.complete(firstTask.getId());

        Task secondTask = currentTask();
        List<RejectTargetView> targets = rejectTargetService.calculateTargets(secondTask);
        assertEquals(1, targets.size());
        assertEquals("firstReview", targets.get(0).getActivityId());

        runtimeService.createChangeActivityStateBuilder()
                .processInstanceId(instanceId)
                .moveActivityIdTo("secondReview", "firstReview")
                .changeState();

        Task reopened = currentTask();
        assertEquals("firstReview", reopened.getTaskDefinitionKey());
    }

    @Test
    void withdrawRequiresOperatorToBeLastHandler() {
        Task firstTask = currentTask();
        // 先受理再同意，使历史任务带受理人
        taskService.setAssignee(firstTask.getId(), "u100");
        taskService.complete(firstTask.getId());

        Task secondTask = currentTask();
        Optional<String> target = withdrawSupport.withdrawTarget(instanceId, "u100");
        assertTrue(target.isPresent());
        assertEquals("firstReview", target.get());

        // 非上一办理人不能撤回
        assertFalse(withdrawSupport.withdrawTarget(instanceId, "u999").isPresent());
    }

    private Task currentTask() {
        return taskService.createTaskQuery()
                .processInstanceId(instanceId)
                .singleResult();
    }
}
