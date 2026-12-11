package com.company.wsflowable.workflow.listener;

import com.company.wsflowable.contract.dto.event.WorkflowEventPayload;
import com.company.wsflowable.domain.outbox.EventType;

/**
 * 流程事件下沉接口：workflow 包只依赖该抽象，发件箱实现位于 notify 包，
 * 由 SeparationBoundaryTest 保证依赖方向不被打破（FR-020）。
 */
public interface ProcessEventSink {

    /**
     * 在流程事务内投递一条待发事件。
     *
     * @param tenantId  接入方租户
     * @param eventType 事件类型
     * @param payload   事件载荷
     */
    void emit(String tenantId, EventType eventType, WorkflowEventPayload payload);
}
