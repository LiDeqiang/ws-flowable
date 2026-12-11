package com.company.wsflowable.application;

import com.company.wsflowable.config.security.ConsumerContextHolder;
import com.company.wsflowable.contract.dto.task.RejectTargetView;
import com.company.wsflowable.contract.dto.task.TaskActionRequest;
import com.company.wsflowable.contract.dto.task.TaskView;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import com.company.wsflowable.workflow.engine.TaskActionFacade;
import com.company.wsflowable.workflow.engine.TaskQueryFacade;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 任务用例应用服务：薄编排层，不依赖任何引擎类型；引擎交互全部委托 workflow 门面。
 */
@Service
public class TaskActionService {

    private final TaskQueryFacade taskQueryFacade;
    private final TaskActionFacade taskActionFacade;

    public TaskActionService(TaskQueryFacade taskQueryFacade, TaskActionFacade taskActionFacade) {
        this.taskQueryFacade = taskQueryFacade;
        this.taskActionFacade = taskActionFacade;
    }

    /**
     * 待办/已办分页查询。
     *
     * @param status   TODO/DONE
     * @param userId   参与者 id
     * @param groupIds 候选组
     * @param page     页码
     * @param size     每页大小
     * @return 任务视图分页
     */
    public Page<TaskView> queryTasks(String status, String userId, Set<String> groupIds,
                                     int page, int size) {
        String tenantId = ConsumerContextHolder.current().getTenantId();
        if ("DONE".equals(status)) {
            return taskQueryFacade.findDone(tenantId, userId, page, size);
        }
        return taskQueryFacade.findTodo(tenantId, userId, groupIds, page, size);
    }

    /**
     * 执行标准办理操作。
     *
     * @param taskId  任务 id
     * @param request 操作请求
     * @return 办理后任务视图
     */
    public TaskView act(String taskId, TaskActionRequest request) {
        return taskActionFacade.act(ConsumerContextHolder.current().getTenantId(), taskId, request);
    }

    /**
     * 查询驳回目标。
     *
     * @param taskId 任务 id
     * @return 历史节点列表
     */
    public List<RejectTargetView> rejectTargets(String taskId) {
        return taskActionFacade.rejectTargets(
                ConsumerContextHolder.current().getTenantId(), taskId);
    }

    /**
     * 校验列表查询参数。
     *
     * @param status 状态参数
     * @param size   分页大小
     */
    public void validateListParams(String status, int size) {
        if (!"TODO".equals(status) && !"DONE".equals(status)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只允许 TODO 或 DONE");
        }
        if (size > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 不能超过 100");
        }
    }

    /**
     * 防止调用方构造空候选组集合时传 null。
     *
     * @param groupId 原始候选组列表
     * @return 非空集合
     */
    public Set<String> safeGroups(List<String> groupId) {
        return groupId == null ? new HashSet<>() : new HashSet<>(groupId);
    }
}
