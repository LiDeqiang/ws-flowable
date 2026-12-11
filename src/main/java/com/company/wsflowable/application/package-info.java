/**
 * 应用服务层：用例编排（发起、查询、办理、通知等），承载事务边界。
 *
 * <p>本层不直接依赖 Flowable 引擎 API，引擎能力一律经 workflow 包的门面获取。</p>
 */
package com.company.wsflowable.application;
