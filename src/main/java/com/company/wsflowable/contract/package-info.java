/**
 * 对外契约对象层：与 openapi.yaml 对齐的请求/响应 DTO。
 *
 * <p>独立于 api 适配层，使 workflow 引擎封装可以返回契约视图而不反向依赖 api 包
 * （SeparationBoundaryTest 强制）；api 控制器只负责 HTTP 绑定，不再私有 DTO。</p>
 */
package com.company.wsflowable.contract;
