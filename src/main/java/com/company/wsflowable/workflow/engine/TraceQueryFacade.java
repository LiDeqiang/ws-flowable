package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.contract.dto.instance.TraceEvent;
import org.flowable.engine.HistoryService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 流转轨迹查询门面（FR-013）：基于引擎历史活动实例重建与实际执行一致的事件序列，
 * 租户隔离由调用前的实例归属校验保证。
 */
@Component
public class TraceQueryFacade {

    private final HistoryService historyService;

    public TraceQueryFacade(HistoryService historyService) {
        this.historyService = historyService;
    }

    /**
     * 查询实例的完整轨迹。
     *
     * @param processInstanceId 实例 id
     * @return 轨迹事件列表（按发生时间升序）
     */
    public List<TraceEvent> trace(String processInstanceId) {
        List<HistoricActivityInstance> activities = historyService
                .createHistoricActivityInstanceQuery()
                .processInstanceId(processInstanceId)
                .orderByHistoricActivityInstanceStartTime().asc()
                .list();
        List<TraceEvent> events = new ArrayList<>(activities.size());
        for (HistoricActivityInstance activity : activities) {
            TraceEvent event = new TraceEvent();
            event.setEventType(activity.getActivityType());
            event.setActivityId(activity.getActivityId());
            event.setActivityName(activity.getActivityName());
            event.setOccurredAt(activity.getStartTime() == null ? null
                    : activity.getStartTime().toInstant()
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString());
            events.add(event);
        }
        return events;
    }
}
