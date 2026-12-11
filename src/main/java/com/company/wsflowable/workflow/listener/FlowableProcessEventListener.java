package com.company.wsflowable.workflow.listener;

import com.company.wsflowable.contract.dto.event.WorkflowEventPayload;
import com.company.wsflowable.domain.outbox.EventType;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEntityEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEvent;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Flowable 引擎事件监听器：把引擎生命周期事件翻译为八类平台事件并经
 * {@link ProcessEventSink} 同事务写入发件箱（FR-010，research R-06）。
 *
 * <p>6.8.1 没有 TASK_CANCELLED 引擎事件，任务取消由用户任务活动的
 * ACTIVITY_CANCELLED 表达；监听器不直接依赖 notify 实现，架构边界由接口守护。</p>
 */
@Component
public class FlowableProcessEventListener implements org.flowable.common.engine.api.delegate.event.FlowableEventListener {

    private final ProcessEventSink sink;
    // 引擎服务懒解析：监听器在引擎构建期被装配，构造期注入引擎服务会形成循环依赖
    private final ObjectProvider<RuntimeService> runtimeServiceProvider;
    private final ObjectProvider<HistoryService> historyServiceProvider;
    private final ObjectProvider<TaskService> taskServiceProvider;

    public FlowableProcessEventListener(ProcessEventSink sink,
                                        ObjectProvider<RuntimeService> runtimeServiceProvider,
                                        ObjectProvider<HistoryService> historyServiceProvider,
                                        ObjectProvider<TaskService> taskServiceProvider) {
        this.sink = sink;
        this.runtimeServiceProvider = runtimeServiceProvider;
        this.historyServiceProvider = historyServiceProvider;
        this.taskServiceProvider = taskServiceProvider;
    }

    private RuntimeService runtimeService() {
        return runtimeServiceProvider.getObject();
    }

    private HistoryService historyService() {
        return historyServiceProvider.getObject();
    }

    private TaskService taskService() {
        return taskServiceProvider.getObject();
    }

    @Override
    public void onEvent(FlowableEvent event) {
        if (!(event instanceof org.flowable.common.engine.api.delegate.event.FlowableEngineEvent)) {
            return;
        }
        org.flowable.common.engine.api.delegate.event.FlowableEngineEvent engineEvent =
                (org.flowable.common.engine.api.delegate.event.FlowableEngineEvent) event;
        FlowableEngineEventType type = (FlowableEngineEventType) event.getType();
        String processInstanceId = engineEvent.getProcessInstanceId();
        if (processInstanceId == null) {
            return;
        }
        switch (type) {
            case PROCESS_STARTED:
                emit(processInstanceId, EventType.INSTANCE_STARTED, null, null);
                break;
            case PROCESS_COMPLETED:
                emit(processInstanceId, EventType.INSTANCE_COMPLETED, null, null);
                break;
            case PROCESS_CANCELLED:
                emit(processInstanceId, EventType.INSTANCE_TERMINATED, null, null);
                break;
            case TASK_CREATED:
                handleTaskEvent(processInstanceId, EventType.TASK_CREATED, engineEvent);
                break;
            case TASK_COMPLETED:
                handleTaskEvent(processInstanceId, EventType.TASK_COMPLETED, engineEvent);
                break;
            case ACTIVITY_CANCELLED:
                if (isUserTaskActivity(engineEvent)) {
                    emit(processInstanceId, EventType.TASK_CANCELLED,
                            activityId(engineEvent), activityName(engineEvent));
                }
                break;
            case ACTIVITY_COMPLETED:
                if (isUserTaskActivity(engineEvent)) {
                    emit(processInstanceId, EventType.ACTIVITY_CHANGED,
                            activityId(engineEvent), activityName(engineEvent));
                }
                break;
            default:
                break;
        }
    }

    private void handleTaskEvent(String processInstanceId, EventType eventType,
                                 org.flowable.common.engine.api.delegate.event.FlowableEngineEvent event) {
        String taskId = event instanceof FlowableEngineEntityEvent
                ? ((org.flowable.task.api.Task) ((FlowableEngineEntityEvent) event).getEntity()).getId()
                : null;
        Task task = taskId == null ? null : taskService().createTaskQuery()
                .taskId(taskId).singleResult();
        WorkflowEventPayload payload = basePayload(processInstanceId);
        payload.setEventType(eventType.name());
        payload.setTaskId(taskId);
        if (task != null) {
            payload.setActivityId(task.getTaskDefinitionKey());
            payload.setActivityName(task.getName());
            payload.setCandidateGroups(taskService().getIdentityLinksForTask(taskId).stream()
                    .filter(link -> link.getGroupId() != null)
                    .map(link -> link.getGroupId())
                    .collect(Collectors.toList()));
        }
        write(processInstanceId, eventType, payload);
    }

    private void emit(String processInstanceId, EventType eventType,
                      String activityId, String activityName) {
        WorkflowEventPayload payload = basePayload(processInstanceId);
        payload.setActivityId(activityId);
        payload.setActivityName(activityName);
        write(processInstanceId, eventType, payload);
    }

    private void write(String processInstanceId, EventType eventType, WorkflowEventPayload payload) {
        ProcessInstance instance = runtimeService().createProcessInstanceQuery()
                .processInstanceId(processInstanceId).singleResult();
        String tenantId = instance != null ? instance.getTenantId() : resolveHistoricTenant(processInstanceId);
        // 无租户流程（引擎内部或未绑定接入方）没有可投递的接入方，直接跳过不发事件
        if (tenantId == null || tenantId.trim().isEmpty()) {
            return;
        }
        MDC.put("processInstanceId", processInstanceId);
        try {
            sink.emit(tenantId, eventType, payload);
        } finally {
            MDC.remove("processInstanceId");
        }
    }

    private WorkflowEventPayload basePayload(String processInstanceId) {
        WorkflowEventPayload payload = new WorkflowEventPayload();
        payload.setInstanceId(processInstanceId);
        ProcessInstance running = runtimeService().createProcessInstanceQuery()
                .processInstanceId(processInstanceId).singleResult();
        if (running != null) {
            payload.setBizNo(running.getBusinessKey());
            payload.setProcessDefKey(running.getProcessDefinitionKey());
            return payload;
        }
        HistoricProcessInstance historic = historyService().createHistoricProcessInstanceQuery()
                .processInstanceId(processInstanceId).singleResult();
        if (historic != null) {
            payload.setBizNo(historic.getBusinessKey());
            payload.setProcessDefKey(historic.getProcessDefinitionKey());
        }
        return payload;
    }

    private String resolveHistoricTenant(String processInstanceId) {
        HistoricProcessInstance historic = historyService().createHistoricProcessInstanceQuery()
                .processInstanceId(processInstanceId).singleResult();
        return historic == null ? null : historic.getTenantId();
    }

    private boolean isUserTaskActivity(
            org.flowable.common.engine.api.delegate.event.FlowableEngineEvent event) {
        // 实体类在模块间不统一，可靠判定方式是该活动 id 是否存在对应历史用户任务
        String activityId = activityId(event);
        if (activityId == null) {
            return false;
        }
        List<HistoricTaskInstance> tasks = historyService().createHistoricTaskInstanceQuery()
                .processInstanceId(event.getProcessInstanceId())
                .taskDefinitionKey(activityId)
                .list();
        return !tasks.isEmpty();
    }

    private String activityId(
            org.flowable.common.engine.api.delegate.event.FlowableEngineEvent event) {
        if (event instanceof FlowableEngineEntityEvent) {
            Object entity = ((FlowableEngineEntityEvent) event).getEntity();
            try {
                return (String) entity.getClass().getMethod("getActivityId").invoke(entity);
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }
        return null;
    }

    private String activityName(
            org.flowable.common.engine.api.delegate.event.FlowableEngineEvent event) {
        if (event instanceof FlowableEngineEntityEvent) {
            Object entity = ((FlowableEngineEntityEvent) event).getEntity();
            try {
                return (String) entity.getClass().getMethod("getActivityName").invoke(entity);
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }
        return null;
    }

    @Override
    public boolean isFailOnException() {
        // 事件写出失败必须让业务事务回滚，保证状态与事件原子性（research R-06）
        return true;
    }

    @Override
    public boolean isFireOnTransactionLifecycleEvent() {
        return false;
    }

    @Override
    public String getOnTransaction() {
        return null;
    }
}
