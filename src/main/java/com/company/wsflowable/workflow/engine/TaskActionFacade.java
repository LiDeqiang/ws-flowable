package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.audit.AuditService;
import com.company.wsflowable.contract.dto.task.RejectTargetView;
import com.company.wsflowable.contract.dto.task.TaskActionRequest;
import com.company.wsflowable.contract.dto.task.TaskView;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import com.company.wsflowable.domain.instance.InstanceBizEntity;
import com.company.wsflowable.domain.instance.InstanceBizRepository;
import com.company.wsflowable.identity.IdentityProvider;
import com.company.wsflowable.workflow.action.ActionExtensionParser;
import com.company.wsflowable.workflow.action.TaskAction;
import com.company.wsflowable.workflow.action.TaskActionContext;
import com.company.wsflowable.workflow.action.TaskActionDispatcher;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flowable.task.api.Task;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 任务办理门面：所有需要触碰引擎 {@link Task} 的编排集中在 workflow 包内，
 * 对 application 层只暴露契约 DTO 与基本类型。
 */
@Component
public class TaskActionFacade {

    private final TaskQueryFacade taskQueryFacade;
    private final ActionExtensionParser actionExtensionParser;
    private final TaskPermissionService permissionService;
    private final RejectTargetService rejectTargetService;
    private final WithdrawSupport withdrawSupport;
    private final TaskActionDispatcher dispatcher;
    private final IdentityProvider identityProvider;
    private final AuditService auditService;
    private final InstanceBizRepository instanceBizRepository;
    private final ObjectMapper objectMapper;

    public TaskActionFacade(TaskQueryFacade taskQueryFacade,
                            ActionExtensionParser actionExtensionParser,
                            TaskPermissionService permissionService,
                            RejectTargetService rejectTargetService,
                            WithdrawSupport withdrawSupport,
                            TaskActionDispatcher dispatcher,
                            IdentityProvider identityProvider,
                            AuditService auditService,
                            InstanceBizRepository instanceBizRepository,
                            ObjectMapper objectMapper) {
        this.taskQueryFacade = taskQueryFacade;
        this.actionExtensionParser = actionExtensionParser;
        this.permissionService = permissionService;
        this.rejectTargetService = rejectTargetService;
        this.withdrawSupport = withdrawSupport;
        this.dispatcher = dispatcher;
        this.identityProvider = identityProvider;
        this.auditService = auditService;
        this.instanceBizRepository = instanceBizRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * 执行标准办理操作，固定顺序：启停 → 权限 → 前置条件 → 分派 → 审计。
     *
     * @param tenantId 接入方租户
     * @param taskId   任务 id
     * @param request  操作请求
     * @return 办理后任务视图
     */
    @Transactional
    public TaskView act(String tenantId, String taskId, TaskActionRequest request) {
        Task task = taskQueryFacade.findTask(tenantId, taskId);
        if (task == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "任务不存在或不属于当前接入方");
        }

        Set<TaskAction> enabled = actionExtensionParser.parseEnabledActions(task);
        if (!enabled.contains(request.getAction())) {
            throw new BusinessException(ErrorCode.ACTION_NOT_SUPPORTED,
                    "当前节点不支持该操作：" + request.getAction());
        }

        Set<String> groupIds = identityProvider.currentGroupIds();
        if (!permissionService.canHandle(task, request.getOperatorId(), groupIds)) {
            auditDeny(task, request);
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权办理该任务");
        }

        TaskActionContext context = buildContext(task, request);
        try {
            dispatcher.dispatch(request.getAction(), context);
        } catch (org.flowable.common.engine.api.FlowableOptimisticLockingException
                | org.flowable.common.engine.api.FlowableObjectNotFoundException ex) {
            // 并发下另一事务已完成/删除任务：乐观锁冲突或任务消失，统一翻译为 409（FR-009）
            throw new BusinessException(ErrorCode.CONFLICT, "任务已被处理，请刷新后重试", ex);
        }
        auditSuccess(task, request);

        Task refreshed = taskQueryFacade.findTask(tenantId, taskId);
        return refreshed == null ? simpleView(task) : taskQueryFacade.toView(refreshed);
    }

    /**
     * 查询驳回目标，租户隔离由门面强制。
     *
     * @param tenantId 接入方租户
     * @param taskId   任务 id
     * @return 历史节点列表
     */
    @Transactional(readOnly = true)
    public List<RejectTargetView> rejectTargets(String tenantId, String taskId) {
        Task task = taskQueryFacade.findTask(tenantId, taskId);
        if (task == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "任务不存在或不属于当前接入方");
        }
        return rejectTargetService.calculateTargets(task);
    }

    private TaskActionContext buildContext(Task task, TaskActionRequest request) {
        String targetActivityId = request.getTargetActivityId();
        switch (request.getAction()) {
            case REJECT:
                if (targetActivityId == null
                        || !rejectTargetService.isLegalTarget(task, targetActivityId)) {
                    throw new BusinessException(ErrorCode.ACTION_NOT_SUPPORTED,
                            "驳回目标不在本实例经过的历史节点范围内");
                }
                break;
            case TRANSFER:
                if (request.getTargetUserId() == null
                        || !identityProvider.userExists(request.getTargetUserId())) {
                    throw new BusinessException(ErrorCode.ACTION_NOT_SUPPORTED, "转办接收人不存在");
                }
                break;
            case WITHDRAW:
                Optional<String> withdrawTarget = withdrawSupport.withdrawTarget(
                        task.getProcessInstanceId(), request.getOperatorId());
                if (!withdrawTarget.isPresent()) {
                    throw new BusinessException(ErrorCode.ACTION_NOT_SUPPORTED,
                            "流程已越过可撤回位置，无法撤回");
                }
                targetActivityId = withdrawTarget.get();
                break;
            default:
                break;
        }
        return new TaskActionContext(task, request.getOperatorId(), request.getComment(),
                targetActivityId, request.getTargetUserId());
    }

    private void auditSuccess(Task task, TaskActionRequest request) {
        Map<String, Object> detail = new HashMap<>();
        detail.put("comment", request.getComment());
        detail.put("targetActivityId", request.getTargetActivityId());
        detail.put("targetUserId", request.getTargetUserId());
        auditService.record(task.getProcessInstanceId(), resolveBizNo(task.getProcessInstanceId()),
                request.getOperatorId(), request.getAction().name(), toJson(detail));
    }

    private void auditDeny(Task task, TaskActionRequest request) {
        Map<String, Object> detail = new HashMap<>();
        detail.put("denied", true);
        detail.put("attemptedAction", request.getAction().name());
        auditService.record(task.getProcessInstanceId(), resolveBizNo(task.getProcessInstanceId()),
                request.getOperatorId(), "ACCESS_DENIED", toJson(detail));
    }

    private String resolveBizNo(String processInstanceId) {
        return instanceBizRepository.findByProcessInstanceId(processInstanceId)
                .map(InstanceBizEntity::getBizNo).orElse(null);
    }

    private String toJson(Map<String, Object> detail) {
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "审计内容序列化失败", ex);
        }
    }

    private TaskView simpleView(Task task) {
        TaskView view = new TaskView();
        view.setTaskId(task.getId());
        view.setInstanceId(task.getProcessInstanceId());
        view.setActivityName(task.getName());
        view.setBizNo(resolveBizNo(task.getProcessInstanceId()));
        view.setAssignee(task.getAssignee());
        return view;
    }
}
