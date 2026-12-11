package com.company.wsflowable.workflow.engine;

import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Set;

/**
 * 任务办理权限校验（FR-008）。位于 workflow 包以避免 application 层触碰引擎 API。
 */
@Component
public class TaskPermissionService {

    private final TaskService taskService;

    public TaskPermissionService(TaskService taskService) {
        this.taskService = taskService;
    }

    /**
     * 判断参与者是否有权办理任务：受理人本人或命中候选用户/候选组。
     *
     * @param task     引擎任务
     * @param userId   参与者 id
     * @param groupIds 参与者候选组
     * @return 是否有权限
     */
    public boolean canHandle(Task task, String userId, Set<String> groupIds) {
        if (userId.equals(task.getAssignee())) {
            return true;
        }
        TaskQuery query = taskService.createTaskQuery()
                .taskId(task.getId())
                .or()
                .taskCandidateUser(userId);
        // 引擎不接受空候选组集合，仅在参与者确有候选组时加入该条件
        if (groupIds != null && !groupIds.isEmpty()) {
            query.taskCandidateGroupIn(new ArrayList<>(groupIds));
        }
        long hits = query.endOr().count();
        return hits > 0;
    }
}
