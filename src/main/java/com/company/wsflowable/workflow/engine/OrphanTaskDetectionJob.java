package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.audit.AuditService;
import com.company.wsflowable.contract.dto.event.WorkflowEventPayload;
import com.company.wsflowable.domain.outbox.EventType;
import com.company.wsflowable.workflow.listener.ProcessEventSink;
import io.micrometer.core.instrument.MeterRegistry;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskInfo;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 孤儿任务周期检测（FR-029）。
 *
 * <p>孤儿定义：无受理人且无任何候选用户/候选组身份链接的运行时任务。命中后只做
 * 三件事——审计留痕、告警指标、经发件箱通知所属接入方；全程不调用任何流程状态
 * 迁移 API，严禁改变流程状态。</p>
 */
@Component
public class OrphanTaskDetectionJob {

    private static final int SCAN_PAGE_SIZE = 100;

    private final TaskService taskService;
    private final RuntimeService runtimeService;
    private final AuditService auditService;
    private final ProcessEventSink eventSink;
    private final MeterRegistry meterRegistry;

    public OrphanTaskDetectionJob(TaskService taskService,
                                  RuntimeService runtimeService,
                                  AuditService auditService,
                                  ProcessEventSink eventSink,
                                  MeterRegistry meterRegistry) {
        this.taskService = taskService;
        this.runtimeService = runtimeService;
        this.auditService = auditService;
        this.eventSink = eventSink;
        this.meterRegistry = meterRegistry;
    }

    /**
     * 周期扫描全部运行时任务并处置孤儿任务。
     */
    @Scheduled(fixedDelayString = "${wsflowable.orphan.scan-interval-ms:300000}")
    public void scan() {
        List<Task> tasks = taskService.createTaskQuery()
                .listPage(0, SCAN_PAGE_SIZE);
        for (Task task : tasks) {
            if (isOrphan(task)) {
                handleOrphan(task);
            }
        }
    }

    private boolean isOrphan(TaskInfo task) {
        if (task.getAssignee() != null) {
            return false;
        }
        return taskService.getIdentityLinksForTask(task.getId()).stream()
                .noneMatch(link -> link.getUserId() != null || link.getGroupId() != null);
    }

    private void handleOrphan(Task task) {
        ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                .processInstanceId(task.getProcessInstanceId()).singleResult();
        String bizNo = instance == null ? null : instance.getBusinessKey();
        String tenantId = instance == null ? null : instance.getTenantId();

        auditService.record(task.getProcessInstanceId(), bizNo, "SYSTEM",
                "TASK_ORPHANED", "{\"taskId\":\"" + task.getId() + "\"}");
        meterRegistry.counter("pwf.task.orphaned").increment();

        if (tenantId != null) {
            WorkflowEventPayload payload = new WorkflowEventPayload();
            payload.setInstanceId(task.getProcessInstanceId());
            payload.setBizNo(bizNo);
            payload.setTaskId(task.getId());
            payload.setActivityId(task.getTaskDefinitionKey());
            payload.setActivityName(task.getName());
            payload.setOperatorId("SYSTEM");
            eventSink.emit(tenantId, EventType.TASK_ORPHANED, payload);
        }
    }
}
