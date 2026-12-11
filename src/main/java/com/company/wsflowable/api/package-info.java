/**
 * 对外适配层：REST 控制器、请求/响应 DTO、全局异常翻译。
 *
 * <p>本层严禁出现 Flowable 引擎实体类型（由 ArchUnit 架构测试强制守护），
 * 只交换显式定义的 DTO。</p>
 */
package com.company.wsflowable.api;
