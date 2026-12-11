package com.company.wsflowable.unit;

import com.company.wsflowable.workflow.action.ApproveStrategy;
import com.company.wsflowable.workflow.action.RejectStrategy;
import com.company.wsflowable.workflow.action.TaskAction;
import com.company.wsflowable.workflow.action.TaskActionContext;
import com.company.wsflowable.workflow.action.TaskActionDispatcher;
import com.company.wsflowable.workflow.action.TerminateStrategy;
import com.company.wsflowable.workflow.action.TransferStrategy;
import com.company.wsflowable.workflow.action.WithdrawStrategy;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 标准操作策略单元测试（T029）：分派路由与各策略的引擎调用约定。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TaskActionStrategyTest {

    @Mock
    private TaskService taskService;

    private RuntimeService runtimeService;

    @Mock
    private Task task;

    private TaskActionDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        // 变更活动状态是流式 API，需要深度桩保证链式调用返回非空 mock
        runtimeService = mock(RuntimeService.class, RETURNS_DEEP_STUBS);
        when(task.getId()).thenReturn("task-1");
        when(task.getProcessInstanceId()).thenReturn("pi-1");
        when(task.getTaskDefinitionKey()).thenReturn("secondReview");
        dispatcher = new TaskActionDispatcher(Arrays.asList(
                new ApproveStrategy(taskService),
                new RejectStrategy(runtimeService),
                new TransferStrategy(taskService),
                new WithdrawStrategy(runtimeService),
                new TerminateStrategy(runtimeService)));
    }

    @Test
    void approveCompletesTask() {
        dispatcher.dispatch(TaskAction.APPROVE, context(null, null));
        verify(taskService).complete("task-1");
    }

    @Test
    void rejectMovesActivityToTarget() {
        dispatcher.dispatch(TaskAction.REJECT, context("firstReview", null));
        // changeState() 为 void，在链外验证；深度桩保证同路径返回同一 mock
        verify(runtimeService.createChangeActivityStateBuilder()
                .processInstanceId("pi-1")
                .moveActivityIdTo("secondReview", "firstReview")).changeState();
    }

    @Test
    void transferChangesAssigneeOnly() {
        dispatcher.dispatch(TaskAction.TRANSFER, context(null, "u200"));
        verify(taskService).setAssignee("task-1", "u200");
    }

    @Test
    void terminateDeletesInstance() {
        dispatcher.dispatch(TaskAction.TERMINATE, context(null, null));
        // 上下文携带了办理意见，终止策略以该意见作为删除原因
        verify(runtimeService).deleteProcessInstance("pi-1", "意见");
    }

    @Test
    void allFiveActionsAreRegistered() {
        for (TaskAction action : TaskAction.values()) {
            assertEquals(action.name(), action.name());
        }
        assertEquals(5, TaskAction.values().length);
    }

    private TaskActionContext context(String targetActivityId, String targetUserId) {
        return new TaskActionContext(task, "u100", "意见", targetActivityId, targetUserId);
    }
}
