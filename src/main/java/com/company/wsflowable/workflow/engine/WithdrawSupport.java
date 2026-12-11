package com.company.wsflowable.workflow.engine;

import org.flowable.engine.HistoryService;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * 撤回前置条件与目标计算（FR-026）。
 *
 * <p>规则：仅当最近一个已完成的用户任务由撤回发起人办理、且其后没有其他已完成
 * 任务时才允许撤回——保证后续节点任务尚未被任何人办理。目标节点即该最近任务的
 * 定义键。</p>
 */
@Component
public class WithdrawSupport {

    private final HistoryService historyService;

    public WithdrawSupport(HistoryService historyService) {
        this.historyService = historyService;
    }

    /**
     * 计算合法撤回目标；不满足前置条件时返回空。
     *
     * @param processInstanceId 实例 id
     * @param operatorId        撤回发起人
     * @return 撤回目标节点 id
     */
    public Optional<String> withdrawTarget(String processInstanceId, String operatorId) {
        List<HistoricTaskInstance> finished = historyService.createHistoricTaskInstanceQuery()
                .processInstanceId(processInstanceId)
                .finished()
                .orderByHistoricTaskInstanceEndTime().desc()
                .list();
        if (finished.isEmpty()) {
            return Optional.empty();
        }
        HistoricTaskInstance lastFinished = finished.get(0);
        if (!operatorId.equals(lastFinished.getAssignee())) {
            return Optional.empty();
        }
        return Optional.of(lastFinished.getTaskDefinitionKey());
    }
}
