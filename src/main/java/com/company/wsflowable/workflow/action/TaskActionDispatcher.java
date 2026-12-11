package com.company.wsflowable.workflow.action;

import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 标准操作分派器：按枚举路由到对应策略，未注册操作直接拒绝。
 */
@Component
public class TaskActionDispatcher {

    private final Map<TaskAction, TaskActionStrategy> strategies =
            new EnumMap<>(TaskAction.class);

    public TaskActionDispatcher(List<TaskActionStrategy> strategyList) {
        for (TaskActionStrategy strategy : strategyList) {
            strategies.put(strategy.supportedAction(), strategy);
        }
    }

    /**
     * 执行标准操作。
     *
     * @param action  操作枚举
     * @param context 操作上下文
     */
    public void dispatch(TaskAction action, TaskActionContext context) {
        TaskActionStrategy strategy = strategies.get(action);
        if (strategy == null) {
            throw new BusinessException(
                    ErrorCode.ACTION_NOT_SUPPORTED, "当前节点不支持该操作：" + action);
        }
        strategy.execute(context);
    }
}
