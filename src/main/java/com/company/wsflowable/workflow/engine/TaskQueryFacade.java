package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.contract.dto.task.TaskView;
import com.company.wsflowable.workflow.action.ActionExtensionParser;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskInfo;
import org.flowable.task.api.TaskQuery;
import org.flowable.engine.TaskService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 任务查询门面：待办/已办的唯一权威数据来源（FR-007，澄清结论一）。
 *
 * <p>所有查询强制 tenantId 过滤；候选人条件覆盖受理人、候选用户与候选组。
 * 调用方只拿到 {@link TaskView}，不接触引擎实体。</p>
 */
@Component
public class TaskQueryFacade {

    private final TaskService taskService;
    private final HistoryService historyService;
    private final RuntimeService runtimeService;
    private final ActionExtensionParser actionExtensionParser;

    public TaskQueryFacade(TaskService taskService,
                           HistoryService historyService,
                           RuntimeService runtimeService,
                           ActionExtensionParser actionExtensionParser) {
        this.taskService = taskService;
        this.historyService = historyService;
        this.runtimeService = runtimeService;
        this.actionExtensionParser = actionExtensionParser;
    }

    /**
     * 分页查询参与者待办。
     *
     * @param tenantId 接入方租户
     * @param userId   参与者 id
     * @param groupIds 候选组集合
     * @param page     页码（从 1 开始）
     * @param size     每页大小
     * @return 任务视图分页
     */
    public Page<TaskView> findTodo(String tenantId, String userId, Set<String> groupIds,
                                   int page, int size) {
        // 租户范围：接入方租户的任务 + 公共定义（无租户）产生的任务
        TaskQuery query = taskService.createTaskQuery()
                .or()
                .taskTenantId(tenantId)
                .taskWithoutTenantId()
                .endOr()
                .or()
                .taskAssignee(userId)
                .taskCandidateUser(userId);
        // 引擎不接受空候选组集合，仅在有候选组时加入该条件
        if (groupIds != null && !groupIds.isEmpty()) {
            query.taskCandidateGroupIn(new ArrayList<>(groupIds));
        }
        query.endOr().orderByTaskCreateTime().desc();
        long total = query.count();
        List<Task> tasks = query.listPage((page - 1) * size, size);

        List<TaskView> views = new ArrayList<>(tasks.size());
        for (Task task : tasks) {
            views.add(toRunningView(task,
                    actionExtensionParser.parseEnabledActions(task)));
        }
        return new PageImpl<>(views, PageRequest.of(page - 1, size), total);
    }

    /**
     * 分页查询参与者已办（历史任务）。
     *
     * @param tenantId 接入方租户
     * @param userId   参与者 id
     * @param page     页码
     * @param size     每页大小
     * @return 任务视图分页
     */
    public Page<TaskView> findDone(String tenantId, String userId, int page, int size) {
        org.flowable.task.api.history.HistoricTaskInstanceQuery historicQuery =
                historyService.createHistoricTaskInstanceQuery()
                        .finished()
                        .or()
                        .taskTenantId(tenantId)
                        .taskWithoutTenantId()
                        .endOr()
                        .or()
                        .taskAssignee(userId)
                        .taskCandidateUser(userId)
                        .endOr()
                        .orderByHistoricTaskInstanceEndTime().desc();
        long total = historicQuery.count();
        List<HistoricTaskInstance> tasks = historicQuery.listPage((page - 1) * size, size);

        List<TaskView> views = new ArrayList<>(tasks.size());
        for (HistoricTaskInstance task : tasks) {
            views.add(toHistoricView(task));
        }
        return new PageImpl<>(views, PageRequest.of(page - 1, size), total);
    }

    /**
     * 按租户加载任务，跨租户访问返回 null，由上层翻译为 403/404。
     *
     * @param tenantId 接入方租户
     * @param taskId   任务 id
     * @return 引擎任务，不存在或跨租户时为 null
     */
    public Task findTask(String tenantId, String taskId) {
        return taskService.createTaskQuery()
                .taskId(taskId)
                .or()
                .taskTenantId(tenantId)
                .taskWithoutTenantId()
                .endOr()
                .singleResult();
    }

    /**
     * 将单个运行时任务转换为带启用操作的视图，供办理门面在操作后刷新使用。
     *
     * @param task 引擎任务
     * @return 任务视图
     */
    public TaskView toView(Task task) {
        return toRunningView(task, actionExtensionParser.parseEnabledActions(task));
    }

    private TaskView toRunningView(Task task, Set<com.company.wsflowable.workflow.action.TaskAction> actions) {
        TaskView view = baseView(task);
        view.setAssignee(task.getAssignee());
        List<String> actionNames = new ArrayList<>();
        actions.forEach(action -> actionNames.add(action.name()));
        view.setEnabledActions(actionNames);
        view.setCreatedAt(toIsoTime(task.getCreateTime()));
        return view;
    }

    private TaskView toHistoricView(HistoricTaskInstance task) {
        TaskView view = baseView(task);
        view.setAssignee(task.getAssignee());
        view.setEnabledActions(Collections.emptyList());
        view.setCreatedAt(toIsoTime(task.getCreateTime()));
        return view;
    }

    private TaskView baseView(TaskInfo task) {
        TaskView view = new TaskView();
        view.setTaskId(task.getId());
        view.setInstanceId(task.getProcessInstanceId());
        view.setActivityName(task.getName());
        view.setBizNo(resolveBizNo(task.getProcessInstanceId()));
        return view;
    }

    private String resolveBizNo(String processInstanceId) {
        ProcessInstance running = runtimeService.createProcessInstanceQuery()
                .processInstanceId(processInstanceId).singleResult();
        if (running != null) {
            return running.getBusinessKey();
        }
        HistoricProcessInstance historic = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(processInstanceId).singleResult();
        return historic == null ? null : historic.getBusinessKey();
    }

    private String toIsoTime(java.util.Date date) {
        if (date == null) {
            return null;
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault()).toString();
    }
}
