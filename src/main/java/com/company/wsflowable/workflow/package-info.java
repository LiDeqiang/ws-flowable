/**
 * 引擎封装层：全仓库唯一允许引用 {@code org.flowable} 引擎 API 的包。
 *
 * <p>包含引擎门面、标准操作策略、流程事件监听器；对外暴露面向领域的接口，
 * 隔离引擎内部数据结构与版本变化（宪法原则二）。</p>
 */
package com.company.wsflowable.workflow;
