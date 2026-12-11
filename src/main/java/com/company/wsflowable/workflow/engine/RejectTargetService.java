package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.contract.dto.task.RejectTargetView;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 自由驳回目标动态计算（FR-026，research R-04）。
 *
 * <p>依据历史活动实例查询本实例实际经过且已完成的用户任务节点，去重并按经过顺序
 * 返回；当前节点不在可选范围内。首个办理节点的历史为空，列表即为空——调用方据此
 * 不展示驳回操作。</p>
 */
@Component
public class RejectTargetService {

    private final HistoryService historyService;
    private final RepositoryService repositoryService;

    public RejectTargetService(HistoryService historyService, RepositoryService repositoryService) {
        this.historyService = historyService;
        this.repositoryService = repositoryService;
    }

    /**
     * 计算任务可驳回的历史节点。
     *
     * @param task 当前任务
     * @return 去重保序的历史节点列表
     */
    public List<RejectTargetView> calculateTargets(Task task) {
        List<HistoricActivityInstance> activities = historyService
                .createHistoricActivityInstanceQuery()
                .processInstanceId(task.getProcessInstanceId())
                .activityType("userTask")
                .finished()
                .orderByHistoricActivityInstanceEndTime().asc()
                .list();

        // LinkedHashMap 去重并保留首次经过顺序
        Map<String, RejectTargetView> distinct = new LinkedHashMap<>();
        for (HistoricActivityInstance activity : activities) {
            String activityId = activity.getActivityId();
            if (activityId.equals(task.getTaskDefinitionKey()) || distinct.containsKey(activityId)) {
                continue;
            }
            distinct.put(activityId,
                    new RejectTargetView(activityId, activity.getActivityName()));
        }
        return new ArrayList<>(distinct.values());
    }

    /**
     * 校验给定目标是否属于合法驳回节点，防止提交未经过的节点（含并行分支）。
     *
     * @param task           当前任务
     * @param targetActivityId 目标节点 id
     * @return 是否合法
     */
    public boolean isLegalTarget(Task task, String targetActivityId) {
        return calculateTargets(task).stream()
                .anyMatch(target -> target.getActivityId().equals(targetActivityId));
    }
}
