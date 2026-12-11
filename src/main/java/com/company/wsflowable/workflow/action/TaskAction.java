package com.company.wsflowable.workflow.action;

/**
 * 全局标准办理操作目录（FR-025，research R-03）。
 *
 * <p>枚举值与 openapi.yaml 的 TaskActionRequest.action 严格一致；目录扩展只能改
 * 代码并走治理评审（FR-028），流程定义中严禁私自定义操作。</p>
 */
public enum TaskAction {
    /** 同意：完成当前任务，沿默认出口流转。 */
    APPROVE,
    /** 驳回：退回到本实例实际经过的历史用户任务节点。 */
    REJECT,
    /** 转办：移交办理权，节点不变。 */
    TRANSFER,
    /** 撤回：后续任务尚未被办理时收回流程。 */
    WITHDRAW,
    /** 终止：提前结束实例并关闭全部任务。 */
    TERMINATE
}
