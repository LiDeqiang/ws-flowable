package com.company.wsflowable.workflow.action;

/**
 * 标准操作策略契约。每个操作一个实现，由分派器按 {@link TaskAction} 枚举路由。
 */
public interface TaskActionStrategy {

    /**
     * 该策略处理的标准操作。
     *
     * @return 操作枚举
     */
    TaskAction supportedAction();

    /**
     * 执行操作；前置条件（启停、权限、参数）由应用服务在调用前校验。
     *
     * @param context 操作上下文
     */
    void execute(TaskActionContext context);
}
