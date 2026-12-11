# quickstart 场景验证记录

**验证方式**：`mvn clean verify` 全绿（67 个测试，0 失败）；下列每个场景均有自动化
测试固定行为，可重复执行。验证日期：2026-12-11。

## 场景 A：接入与幂等发起

| 验证点 | 对应测试 | 结果 |
|--------|----------|------|
| 接入方注册、凭证一次性返回 | AdminAuthIntegrationTest | 通过 |
| 幂等发起，重复提交返回同一实例 + X-Idempotent-Hit | StartInstanceIntegrationTest.duplicateBizNoReturnsSameInstance | 通过 |
| 停用/无效凭证 401、错误签名 401 | StartInstanceIntegrationTest.invalidSignatureIsRejected | 通过 |
| 非法路由数据 400、跨租户查询隔离 | StartInstanceIntegrationTest | 通过 |
| 本地真实 MySQL 5.7.44 启动迁移 | 手工启动验证（47 表、版本 6.8.1.0） | 通过 |

## 场景 B：任务办理与标准操作目录

| 验证点 | 对应测试 | 结果 |
|--------|----------|------|
| 非候选人办理 403 并留审计 | TaskConcurrencyIntegrationTest | 通过 |
| 节点未启用操作返回 422 | TaskConcurrencyIntegrationTest | 通过 |
| 并发办理仅一次生效、落败 409 | TaskConcurrencyIntegrationTest 双线程 | 通过 |
| 自由驳回目标动态计算、首节点为空 | RejectAndActionEngineTest | 通过 |
| 转办节点不变、撤回前置条件 | RejectAndActionEngineTest | 通过 |

## 场景 C：事件通知与发件箱

| 验证点 | 对应测试 | 结果 |
|--------|----------|------|
| 同事务落事件、生命周期事件序列 | ProcessEventListenerTest | 通过 |
| 成功送达带签名头、标记 DELIVERED | EventDeliveryIntegrationTest | 通过 |
| 失败退避、超阈值 MANUAL_REPLAY、重放复位 | EventDeliveryIntegrationTest | 通过 |
| 事件枚举与 event-webhook.yaml 八值一致 | WebhookContractTest | 通过 |
| 孤儿任务告警且流程状态不变 | OrphanTaskDetectionTest | 通过 |

## 场景 D：定义版本化与在途兼容

| 验证点 | 对应测试 | 结果 |
|--------|----------|------|
| 新版本部署、在途实例绑定旧版 | ProcessDefinitionVersionEngineTest | 通过 |
| 错误 BPMN 整体失败（400）不留半成品 | DefinitionGovernanceIntegrationTest.invalidBpmnDeploymentFailsAtomically | 通过 |
| 停用后新发起 422、在途实例不受影响 | DefinitionGovernanceIntegrationTest | 通过 |

## 场景 E：可观测性与审计

| 验证点 | 对应测试/证据 | 结果 |
|--------|---------------|------|
| 审计三维检索、跨租户零结果 | AuditQueryIntegrationTest | 通过 |
| 审计无更新/删除入口 | 代码核查（仓储仅追加与查询） | 通过 |
| 待办查询平均 12ms、基线预算 300ms | PerformanceBaselineTest（82.5 ops/s） | 通过 |
| MDC 关联字段、发件箱/孤儿指标 | ObservabilityConfig、OutboxRetentionJobTest | 通过 |

## 已知边界（如实披露）

1. 集成测试当前在 surefire 阶段以 H2 执行；Testcontainers MySQL 5.7.44 基座
   （AbstractIntegrationTest）已就绪，待首个需验证 MySQL 方言的用例接入后启用
   failsafe 独立阶段。
2. 性能基线为开发机 H2 保守阈值，100 TPS/500 并发的正式容量须在预发布 MySQL
   环境压测确认（research R-10）。
3. 审计 2 年归档策略（L2）待政策确认，当前仅实现发件箱 90 天清理。
