package com.company.wsflowable.api.task;

import com.company.wsflowable.application.TaskActionService;
import com.company.wsflowable.contract.dto.PageResponse;
import com.company.wsflowable.contract.dto.task.RejectTargetView;
import com.company.wsflowable.contract.dto.task.TaskActionRequest;
import com.company.wsflowable.contract.dto.task.TaskView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 任务端点：待办/已办查询、驳回目标计算、标准操作办理。本类不出现任何引擎类型。
 */
@RestController
@RequestMapping("/tasks")
public class TaskController {

    private final TaskActionService taskActionService;

    public TaskController(TaskActionService taskActionService) {
        this.taskActionService = taskActionService;
    }

    /**
     * 按参与者查询待办/已办（平台为唯一权威数据源，FR-007）。
     *
     * @param status  TODO/DONE
     * @param userId  参与者 id
     * @param groupId 候选组，可重复
     * @param page    页码
     * @param size    每页大小
     * @return 任务分页
     */
    @GetMapping
    public PageResponse<TaskView> list(@RequestParam String status,
                                       @RequestParam String userId,
                                       @RequestParam(required = false) List<String> groupId,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        taskActionService.validateListParams(status, size);
        return PageResponse.of(taskActionService.queryTasks(
                status, userId, taskActionService.safeGroups(groupId), page, size), view -> view);
    }

    /**
     * 动态计算可驳回的历史节点（自由驳回，R-04）。
     *
     * @param taskId 任务 id
     * @return 历史节点列表，首节点为空列表
     */
    @GetMapping("/{taskId}/reject-targets")
    public List<RejectTargetView> rejectTargets(@PathVariable String taskId) {
        return taskActionService.rejectTargets(taskId);
    }

    /**
     * 执行标准办理操作（FR-025～FR-028）。
     *
     * @param taskId  任务 id
     * @param request 操作请求
     * @return 办理后任务视图
     */
    @PostMapping("/{taskId}/actions")
    public TaskView act(@PathVariable String taskId,
                        @Valid @RequestBody TaskActionRequest request) {
        return taskActionService.act(taskId, request);
    }
}
