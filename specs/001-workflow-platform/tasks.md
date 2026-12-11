---
description: "流程中台基础能力任务清单"
---

# Tasks: 流程中台基础能力（统一流程服务）

**Input**: 来自 `/specs/001-workflow-platform/` 的设计文档（spec.md、plan.md、research.md、data-model.md、contracts/、quickstart.md）

**Prerequisites**: plan.md、spec.md（必需）；research.md、data-model.md、contracts/、quickstart.md（本功能均已具备）

**Tests**: 宪法原则三规定测试先行不可协商，本清单强制包含测试任务。每个用户故事阶段的测试任务必须先编写、确认失败（红），再编写实现（绿），最后重构。

**Organization**: 任务按用户故事分组，保证每个故事可独立实现、独立测试、独立交付。

## Format: `[ID] [P?] [Story] 描述`

- **[P]**：可并行（不同文件、不依赖未完成任务）
- **[Story]**：所属用户故事（US1～US4）；Setup、Foundational、Polish 阶段不带故事标签
- 每个任务均给出精确文件路径；数据约束以 `data-model.md` 的 `实体.字段` 为权威来源，任务中显式引用而不复述约束全文

## Path Conventions

- 基础包：`src/main/java/com/company/wsflowable/`
- 测试包：`src/test/java/com/company/wsflowable/{unit,engine,integration,arch}/`
- 流程定义：`src/main/resources/processes/`；迁移脚本：`src/main/resources/db/migration/`

---

## Phase 1: Setup（共享基础设施）

**Purpose**: 工程初始化与技术栈基线（宪法锁定 JDK 1.8 / Flowable 6.8.1 / Spring Boot 2.7.18 / Maven）

- [X] T001 创建 `pom.xml`：parent 锁定 spring-boot-starter-parent 2.7.18，maven.compiler.source/target=1.8，依赖管理锁定 flowable 6.8.1（flowable-spring-boot-starter-process）、springdoc-openapi 1.7.x、flyway、micrometer、MySQL 8 驱动、H2、JUnit5、Mockito、Testcontainers、ArchUnit
- [X] T002 [P] 按 plan.md 结构创建分层包与 `package-info.java`（api、application、workflow、domain、identity、notify、audit、config），包说明注释使用中文
- [X] T003 [P] 创建 `src/main/resources/application.yml` 及 `application-local.yml`、`application-test.yml`：关闭 Flowable 自动建表/更新（database-schema-update=false），测试 profile 使用 H2
- [X] T004 [P] 配置 `src/main/resources/logback-spring.xml`：结构化日志模式，预留 MDC 字段 processInstanceId、bizNo、taskId（research R-09）
- [X] T005 [P] 在 `src/main/java/com/company/wsflowable/config/ObservabilityConfig.java` 配置 Micrometer 指标与 actuator 端点
- [X] T006 [P] 配置 Maven 测试分组与构建门禁：`mvn clean verify` 串联 unit、engine、integration、arch 四类测试，任一失败构建失败

---

## Phase 2: Foundational（阻塞性前置基础）

**Purpose**: 所有用户故事共享的迁移、安全、引擎封装与测试基座

> **CRITICAL**: 本阶段完成前不得开始任何用户故事任务。

- [X] T007 编写 Flyway 迁移 `src/main/resources/db/migration/V1__flowable_engine_6_8_1_mysql.sql`：纳入 Flowable 6.8.1 官方 MySQL 建表 DDL（research R-08），本地 H2 测试提供等价脚本
- [X] T008 编写 Flyway 迁移 `src/main/resources/db/migration/V2__platform_tables.sql`：按 data-model.md §2 创建 pwf_consumer、pwf_instance_biz、pwf_event_outbox、pwf_audit_log、pwf_process_def_state 五表及全部索引、唯一键
- [X] T009 [P] 在 `src/main/java/com/company/wsflowable/domain/` 创建五张平台表的实体与仓储接口，字段约束引用 data-model.md §2 各表定义（长度、可空、枚举以权威模型为准，不得自行放宽）
- [X] T010 [P] 在 `src/main/java/com/company/wsflowable/api/error/` 创建统一错误模型与全局异常处理器，输出契约 `contracts/openapi.yaml` 中 ErrorResponse（code、中文 message、traceId）
- [X] T011 [P] 在 `src/main/java/com/company/wsflowable/config/ConsumerAuthFilter.java` 实现接入方 HMAC 认证过滤器（X-Consumer-Key/X-Timestamp/X-Signature），凭证校验引用 `pwf_consumer.secret_cipher`（AES-GCM 密文）、停用拒绝引用 `pwf_consumer.status`
- [X] T011a [P] 在 `src/main/java/com/company/wsflowable/config/AdminAuthFilter.java` 实现管理端 Bearer 令牌认证：仅拦截 /admin/**，校验管理员角色，失败统一翻译为 401/403（对齐 openapi.yaml 的 AdminAuth 安全方案）
- [X] T011b [P] 在 `src/test/java/com/company/wsflowable/integration/AdminAuthIntegrationTest.java` 编写安全测试：无令牌 401、非管理员 403、管理员 2xx，并对四个 /admin 端点（consumers、process-definitions、disable、events/replay）逐一固定
- [X] T012 [P] 在 `src/main/java/com/company/wsflowable/identity/IdentityProvider.java` 创建身份提供方抽象与网关传播头适配器（research R-07），平台不管理终端用户口令
- [X] T013 [P] 在 `src/main/java/com/company/wsflowable/workflow/engine/FlowableEngineConfig.java` 配置引擎：tenantId 传播、关闭自动 schema、异步作业执行器与作业重试参数
- [X] T014 [P] 在 `src/main/java/com/company/wsflowable/audit/` 创建只追加审计仓储与服务：映射 `pwf_audit_log` 全部字段（instance_id/biz_no/operator_id 索引、action(32)、detail JSON、occurred_at），不提供更新/删除方法（FR-022）
- [X] T015 [P] 在 `src/test/java/com/company/wsflowable/arch/EngineBoundaryTest.java` 编写 ArchUnit 规则：仅 `..workflow..` 可引用 `org.flowable..`；`..api..` 不得出现引擎实体类型；控制器不得依赖仓储实现（research R-11）
- [X] T015a [P] 在 `src/test/java/com/company/wsflowable/arch/SeparationBoundaryTest.java` 编写架构规则：(1) 禁止出现以具体业务系统命名的包或类（公共包命名约定校验）；(2) workflow 包不得依赖 api 包或 notify 中的接入方回调实现，只能依赖 domain 与回调抽象接口；(3) 流程变量写入只能经由 T024 的白名单校验入口，禁止其他类直接调用引擎变量 API（FR-018～FR-020 的可执行门禁）
- [X] T016 [P] 在 `src/test/java/com/company/wsflowable/engine/AbstractEngineTest.java` 与 `src/test/java/com/company/wsflowable/integration/AbstractIntegrationTest.java` 创建 H2 引擎测试基座与 Testcontainers 集成测试基座（MySQL 镜像固定 5.7.44，见 research R-12）
- [X] T017 [P] 在 `src/test/java/com/company/wsflowable/integration/ContractTestBase.java` 搭建 OpenAPI 契约一致性测试基座，加载 `contracts/openapi.yaml` 校验实际端点与 DTO

**Checkpoint**: 基础就绪，用户故事可开始并行；T015 架构规则在此刻即应可运行并守护后续所有代码。

---

## Phase 3: User Story 1 — 业务系统接入并发起流程（Priority: P1）🎯 MVP

**Goal**: 接入方注册、凭证认证、幂等发起流程实例、按业务单据标识查询状态与租户隔离。

**Independent Test**: 注册模拟接入方 → 携带 bizNo 发起实例 → 重复发起命中同一实例 → 按 bizNo 查到状态；停用凭证与跨租户访问均被拒绝。对应 quickstart 场景 A。

### Tests for User Story 1（先写并确认失败）

- [X] T018 [P] [US1] 在 `src/test/java/com/company/wsflowable/integration/ProcessInstanceContractTest.java` 编写 POST /process-instances、GET /process-instances/by-biz/{bizNo}、GET /process-instances/{id} 的契约测试
- [X] T019 [P] [US1] 在 `src/test/java/com/company/wsflowable/unit/IdempotencyServiceTest.java` 编写幂等单测：并发/重复提交下唯一键 `pwf_instance_biz (consumer_id, biz_no)` 冲突时返回既有 process_instance_id（FR-005）
- [X] T020 [P] [US1] 在 `src/test/java/com/company/wsflowable/integration/StartInstanceIntegrationTest.java` 编写集成测试：正常发起、停用接入方 401、停用定义拒绝、非法路由数据 409、业务单据作废回调返回 422、跨租户查询 403
- [X] T021 [P] [US1] 在 `src/test/java/com/company/wsflowable/engine/StartInstanceEngineTest.java` 编写 H2 引擎测试：发起时携带 tenantId、businessKey=bizNo，路由变量按 data-model.md §5 白名单校验，未声明变量拒绝写入

### Implementation for User Story 1

- [X] T022 [US1] 在 `src/main/java/com/company/wsflowable/api/admin/ConsumerAdminController.java` 与 `application/ConsumerService.java` 实现 POST /admin/consumers；字段引用 `pwf_consumer.consumer_key`(唯一,64)、`secret_cipher`(256,AES-GCM 密文)、`name`(128)、`notify_url`(256,https)、`status`(ENABLED/DISABLED)，凭证仅一次性明文返回
- [X] T023 [US1] 在 `src/main/java/com/company/wsflowable/domain/instance/InstanceBizRepository.java` 与 `application/IdempotencyService.java` 实现幂等映射：引用 `pwf_instance_biz` 唯一键、`process_instance_id`(64)、`process_def_key`(64)，同事务先插映射再启动实例
- [X] T024 [US1] 在 `src/main/java/com/company/wsflowable/workflow/engine/ProcessEngineFacade.java` 实现部署校验与发起门面：tenantId 透传、businessKey 绑定、路由变量白名单（data-model.md §5：禁业务明细/密钥/敏感信息）
- [X] T025 [US1] 在 `src/main/java/com/company/wsflowable/api/instance/ProcessInstanceController.java` 与 `application/ProcessInstanceService.java` 实现 POST /process-instances，含 X-Idempotent-Hit 响应头与 StartInstanceRequest/ProcessInstanceView DTO（字段与 openapi.yaml 一致）
- [X] T026 [P] [US1] 在同控制器实现 GET /process-instances/by-biz/{bizNo} 与 GET /process-instances/{id}，所有查询强制 tenantId 过滤，越权返回 403（FR-003/006）
- [X] T027 [P] [US1] 在 `src/main/java/com/company/wsflowable/notify/ConsumerCallbackClient.java` 实现接入方业务校验回调客户端（显式超时、失败不阻断时的错误翻译为 422），回调接口仅用于获取业务能力结果，平台内嵌业务逻辑（FR-020）
- [X] T027a [P] [US1] 在 `src/test/java/com/company/wsflowable/integration/TerminateInstanceIntegrationTest.java` 编写测试：本接入方终止成功且任务批量关闭、跨接入方终止 403 留痕、已结束实例终止返回 409；事件断言在 US3 监听器测试中补齐（FR-024）
- [X] T027b [US1] 在 `api/instance/ProcessInstanceController.java` 与 `application/` 下实现 POST /process-instances/{id}/termination，归属权校验复用 T026 的 tenantId 过滤，终止动作经 workflow 引擎门面执行（依赖 T024、T027a，FR-024）

**Checkpoint**: US1 独立可用，构成 MVP；quickstart 场景 A 全部断言可通过。

---

## Phase 4: User Story 2 — 参与者办理流程任务（Priority: P2）

**Goal**: 统一待办/已办查询、全局标准操作目录（同意、驳回、转办、撤回、终止）、自由驳回与并发/权限控制。

**Independent Test**: 在 US1 发起的实例上，候选人完成同意与自由驳回各一次；非候选人被拒、并发办理仅一次生效、未启用操作返回 422。对应 quickstart 场景 B。

### Tests for User Story 2（先写并确认失败）

- [X] T028 [P] [US2] 在 `src/test/java/com/company/wsflowable/integration/TaskActionContractTest.java` 编写 GET /tasks、GET /tasks/{id}/reject-targets、POST /tasks/{id}/actions 契约测试（含 TaskActionRequest 枚举与 TaskView.enabledActions）
- [X] T029 [P] [US2] 在 `src/test/java/com/company/wsflowable/unit/TaskActionStrategyTest.java` 编写五类操作策略单测：启用/禁用判定、意见必填规则、转办目标校验、撤回前置条件、终止权限
- [X] T030 [P] [US2] 在 `src/test/java/com/company/wsflowable/engine/RejectAndActionEngineTest.java` 编写 H2 引擎测试：同意默认出口、自由驳回经 changeActivityState 迁移到历史节点、并行分支仅可选本分支历史节点、异步作业节点迁移专项（research R-04 已知约束）、首节点无驳回目标、撤回于后续任务被办理后失败
- [X] T031 [P] [US2] 在 `src/test/java/com/company/wsflowable/integration/TaskConcurrencyIntegrationTest.java` 编写并发办理 409、越权 403 留痕、ACTION_NOT_SUPPORTED 422、转办双审计记录测试（FR-009/027）

### Implementation for User Story 2

- [X] T032 [P] [US2] 在 `src/main/resources/processes/` 示例 BPMN 与 `workflow/action/ActionExtensionParser.java` 实现节点级启停扩展元素解析（research R-03），配置随定义版本化，无独立配置表
- [X] T033 [P] [US2] 在 `src/main/java/com/company/wsflowable/workflow/action/TaskAction.java` 创建 APPROVE/REJECT/TRANSFER/WITHDRAW/TERMINATE 枚举（与 openapi.yaml 枚举值严格一致）及各策略类，目录扩展只能改代码并走治理评审（FR-025/028）
- [X] T034 [US2] 在 `workflow/engine/TaskQueryFacade.java` 与 `api/task/TaskController.java` 实现 GET /tasks：tenantId 过滤的待办（运行时）/已办（历史）查询、候选组过滤、分页，输出 TaskView DTO（FR-007，平台为唯一权威来源）
- [X] T035 [US2] 在 `workflow/engine/RejectTargetService.java` 实现基于历史活动实例（ACT_HI_ACTINST）的可驳回节点动态计算（去重保序）与 GET /tasks/{id}/reject-targets，非历史节点目标运行时拒绝
- [X] T036 [US2] 在 `api/task/TaskActionController.java` 与 `application/TaskActionService.java` 实现 POST /tasks/{id}/actions 统一分派，引擎乐观锁冲突翻译为 409"任务已被处理"，未启用操作翻译为 422
- [X] T037 [US2] 在 `application/TaskPermissionService.java` 实现候选人/候选组办理权限校验（经 IdentityProvider 解析），越权拒绝并调用审计服务留痕（FR-008）
- [X] T038 [US2] 将五类操作全部接入审计：办理意见、驳回目标 activityId、转办接收人写入 `pwf_audit_log.detail`（JSON 快照），action 取值引用 `pwf_audit_log.action`(32)
- [X] T038a [P] [US2] 在 `src/test/java/com/company/wsflowable/integration/AuditQueryIntegrationTest.java` 编写 GET /audit-logs 契约与集成测试：按实例 id、业务单据标识、操作人三维过滤、分页、跨租户 403、审计记录无更新/删除入口（FR-023，10 秒检索纳入 T057 基线）
- [X] T038b [US2] 在 `src/main/java/com/company/wsflowable/api/audit/AuditController.java` 与 `audit/AuditQueryService.java` 实现 GET /audit-logs，只读复用 T014 仓储，强制 tenantId 过滤，输出 AuditLogView DTO（依赖 T014、T038a，FR-023）

**Checkpoint**: US1 + US2 端到端跑通审批流；quickstart 场景 B 全部断言可通过。

---

## Phase 5: User Story 3 — 流程状态变更主动通知接入方（Priority: P2）

**Goal**: 事务发件箱、八类事件 Webhook 可靠投递、退避重试、人工重放、流转轨迹对账。

**Independent Test**: 桩件接收端跑通完整流程收到全序列事件；接收端宕机后自动重试恢复，超阈值转人工重放；按实例查询轨迹与送达记录一致。对应 quickstart 场景 C。

### Tests for User Story 3（先写并确认失败）

- [X] T039 [P] [US3] 在 `src/test/java/com/company/wsflowable/integration/WebhookContractTest.java` 依据 `contracts/event-webhook.yaml` 编写桩件接收端契约测试：请求头、eventId 幂等、八类 eventType 枚举（含 TASK_ORPHANED）与必填字段
- [X] T040 [P] [US3] 在 `src/test/java/com/company/wsflowable/unit/OutboxStateMachineTest.java` 编写发件箱状态机单测：PENDING→RETRYING→DELIVERED、超上限→MANUAL_REPLAY、退避时间计算、eventId 去重
- [X] T041 [P] [US3] 在 `src/test/java/com/company/wsflowable/integration/EventDeliveryIntegrationTest.java` 编写集成测试：同事务落箱、接收端宕机重试、恢复后送达、人工重放端点、任务事件 10 秒内送达率采样（SC-008）
- [X] T042 [P] [US3] 在 `src/test/java/com/company/wsflowable/engine/ProcessEventListenerTest.java` 编写监听器引擎测试：任务创建/取消/完成与实例生命周期事件在业务事务内写出站记录，回滚时事件同步回滚
- [X] T042a [P] [US3] 在 `src/test/java/com/company/wsflowable/integration/StaleCacheReconciliationIntegrationTest.java` 编写测试：模拟接入方本地待办缓存陈旧（漏收任务事件导致与平台视图不一致），重新调用 GET /tasks 后结果与平台权威数据 100% 一致；同时断言平台办理与状态判定逻辑不读取任何接入方侧缓存（FR-010a、SC-008）

### Implementation for User Story 3

- [X] T043 [P] [US3] 在 `src/main/java/com/company/wsflowable/notify/OutboxRepository.java` 实现发件箱仓储，字段引用 `pwf_event_outbox`：`event_id`(64,唯一)、`event_type`(八值枚举，含 TASK_ORPHANED)、`status`(PENDING/RETRYING/DELIVERED/MANUAL_REPLAY)、`retry_count`、`next_retry_at`、`last_error`、`biz_no`(128)、`delivered_at`
- [X] T044 [US3] 在 `src/main/java/com/company/wsflowable/workflow/listener/` 实现任务与流程事件监听器，同事务写发件箱并补齐 MDC 关联字段（research R-06）
- [X] T045 [US3] 在 `notify/WebhookDeliveryScheduler.java` 实现指数退避调度投递：HMAC 签名头、显式超时、2xx 判定送达、eventId 透传供接入方去重（FR-010/011）
- [X] T046 [US3] 在 `api/admin/EventAdminController.java` 实现 POST /admin/events/{eventId}/replay 人工重放与超阈值告警钩子，MANUAL_REPLAY 记录不得物理删除（FR-012）
- [X] T047 [US3] 在 `api/instance/` 实现 GET /process-instances/{instanceId}/trace 全量轨迹查询，事件结构对齐契约 TraceEvent，供接入方对账补偿（FR-013）
- [X] T048 [P] [US3] 在 `config/ObservabilityConfig.java` 注册发件箱投递成功/重试/待重放计数器与任务积压指标，支撑 SC-004/SC-008 度量
- [X] T048a [P] [US3] 在 `src/test/java/com/company/wsflowable/engine/OrphanTaskDetectionTest.java` 编写引擎测试：构造无候选人任务，检测后 (1) 产生审计记录与孤儿任务告警指标、(2) 发件箱生成归属所属接入方的 TASK_ORPHANED 事件，且流程节点不发生迁移；正常任务不误报（FR-029）
- [X] T048b [US3] 在 `src/main/java/com/company/wsflowable/workflow/engine/OrphanTaskDetectionJob.java` 实现周期扫描：命中后写审计（复用 T014）、注册 Micrometer 告警指标（接入 T048 配置）、经发件箱向所属接入方投递 TASK_ORPHANED；检测全程不调用任何流程状态迁移 API（FR-029）

**Checkpoint**: 流程事实可靠送达，通知闭环可独立验收；quickstart 场景 C 全部断言可通过。

---

## Phase 6: User Story 4 — 流程定义版本化部署与治理（Priority: P3）

**Goal**: 定义新版本部署、在途实例绑定旧版本、停用定义阻止新发起、错误部署原子失败。

**Independent Test**: 同键定义部署 v1/v2，升级前后各发一例，新例走 v2、在途例走 v1 跑完；错误资源包 400 整体失败；停用后新发起被拒而在途实例不受影响。对应 quickstart 场景 D。

### Tests for User Story 4（先写并确认失败）

- [X] T049 [P] [US4] 在 `src/test/java/com/company/wsflowable/engine/ProcessDefinitionVersionEngineTest.java` 编写版本引擎测试：同 processDefKey 多版本部署，新发起取最新版，在途实例始终按发起版本执行至结束（FR-015）
- [X] T050 [P] [US4] 在 `src/test/java/com/company/wsflowable/integration/DefinitionGovernanceIntegrationTest.java` 编写集成测试：结构性错误资源包返回 400 且线上版本不受影响（FR-017）、停用后发起拒绝、在途实例继续执行（FR-016）

### Implementation for User Story 4

- [X] T051 [US4] 在 `src/main/java/com/company/wsflowable/domain/defstate/ProcessDefStateRepository.java` 实现停用标记仓储，引用 `pwf_process_def_state`（process_def_key、tenant_id、enabled 布尔、updated_by/at）
- [X] T052 [US4] 在 `api/admin/ProcessDefinitionAdminController.java` 与 `workflow/engine/DeploymentService.java` 实现 POST /admin/process-definitions（multipart 资源包、部署前结构校验、错误整体回滚），返回 ProcessDefinitionView（定义标识+新版本号）
- [X] T053 [US4] 实现 POST /admin/process-definitions/{key}/disable，并在 T024 发起门面增加启用状态检查：停用拒绝新发起、在途实例不干预
- [X] T053a [P] [US4] 在 `src/test/java/com/company/wsflowable/integration/DefinitionListContractTest.java` 编写 GET /admin/process-definitions 契约测试（分页、按 key 过滤、AdminAuth 401/403）
- [X] T054 [US4] 实现部署历史与定义列表查询 GET /admin/process-definitions（键、版本号、部署时间、启用状态，关联 pwf_process_def_state），为 FR-021 公共定义复用率统计提供数据基础

**Checkpoint**: 四个故事全部独立可用；quickstart 场景 D 全部断言可通过。

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: 跨故事质量门禁与验收收尾。

- [X] T055 [P] 全量执行 T015 ArchUnit 规则并清零违规，确认引擎封装边界与 DTO 纯净性
- [X] T056 [P] 按 `quickstart.md` 场景 A～E 逐项执行并留存验证记录（含场景 E 可观测性与审计 10 秒检索）
- [X] T057 [P] 在 `src/test/java/com/company/wsflowable/integration/PerformanceBaselineTest.java` 建立 100 TPS/500 并发基线压测，验证 95% 查询 ≤3 秒（SC-002，容量假设见 research R-10）
- [X] T058 [P] 中文交付物审计：README、运维手册、全部 Javadoc 与代码注释为中文，标识符保持英文（宪法中文条款）
- [X] T059 [P] 安全加固复核：密钥不入流程变量/日志/测试夹具、HMAC 校验、接入方隔离测试矩阵、敏感变量历史检查
- [X] T060 [P] 在 `notify/OutboxRetentionJob.java` 实现发件箱送达记录 90 天归档清理（data-model.md §7），审计记录不受影响
- [X] T061 [P] 执行 `mvn clean verify` 全绿与 OpenAPI 漂移检查（契约与实现零偏差）
- [X] T061a [P] 编写 `specs/001-workflow-platform/checklists/separation-review.md` 流程/业务分离评审检查单：FR-018（无业务规则判定）、FR-019（仅最小路由数据）、FR-020（业务能力只经回调）、FR-021（公共定义复用准入）逐条检查项，并在 T062 合规评审与后续 PR 模板中固定引用
- [X] T062 按宪法"完成定义"召开合规评审：测试先行证据、流程定义版本化、可观测性覆盖、宪法偏离登记（本功能预期为零偏离）

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 Setup**：无依赖，立即开始
- **Phase 2 Foundational**：依赖 Phase 1，阻塞全部用户故事
- **Phase 3～6（US1～US4）**：均依赖 Foundational 完成；故事间优先级顺序 US1 → US2 → US3 → US4，人员充足时 US2 与 US3 可在 US1 完成后并行（两者文件域不同：US2 在 workflow/action 与 api/task，US3 在 notify 与 workflow/listener）
- **Phase 7 Polish**：依赖全部计划交付的故事完成

### User Story Dependencies

- **US1（P1）**：Foundational 后即可开始，无故事间依赖，是 MVP
- **US2（P2）**：依赖 US1 的发起能力产生实例与认证上下文；任务查询/操作代码独立成包
- **US3（P2）**：依赖 US1 的实例与 T044 监听器挂载点；投递链路与 US2 无代码耦合，可并行
- **US4（P3）**：部署门面 T052 被 T024 发起流程复用，但其治理端点独立；停用检查回合入 US1 门面，需在 US1 之后合入

### Within Each User Story

- 测试任务先写并确认失败（红），再写实现（绿），最后重构——宪法原则三
- 模型/枚举 → 门面/服务 → 控制器端点 → 集成验证
- 故事检查点通过后再进入下一优先级

### Parallel Opportunities

- Phase 1 中 T002～T006 均标 [P]，不同配置文件无冲突
- Phase 2 中 T009～T017 标 [P] 的任务分属不同包，可并行；T007→T008 有迁移版本顺序依赖，不可并行
- 每个故事内标 [P] 的测试任务可一次性并行铺开
- US1 检查点后，US2 与 US3 可由两名开发并行承担

---

## Parallel Example: User Story 2

```bash
# 并行铺开 US2 全部测试任务（不同测试文件，红灯应同时可见）：
Task: "T028 TaskActionContractTest（契约）"
Task: "T029 TaskActionStrategyTest（单元）"
Task: "T030 RejectAndActionEngineTest（H2 引擎）"
Task: "T031 TaskConcurrencyIntegrationTest（集成）"

# 测试确认失败后，并行实现无依赖的基础件：
Task: "T032 BPMN 扩展元素解析器"
Task: "T033 TaskAction 枚举与策略骨架"
# 随后串行收口：T034 → T035 → T036（统一分派依赖前两者）→ T037 → T038
```

---

## Implementation Strategy

### MVP First（仅 User Story 1）

1. 完成 Phase 1 Setup 与 Phase 2 Foundational（关键阻塞）
2. 完成 Phase 3（US1），按红—绿—重构执行 T018～T027
3. **STOP and VALIDATE**：独立运行 quickstart 场景 A，演示接入、幂等发起、查询与隔离
4. 此时即可作为最小可用流程服务对内发布

### Incremental Delivery

1. Setup + Foundational → 平台基座
2. +US1 → MVP 上线（第一个业务系统可接入）
3. +US2 → 审批办理闭环
4. +US3 → 事件可靠送达，业务系统状态联动
5. +US4 → 定义治理与规模化运营
6. Phase 7 收尾，对照 SC-001～SC-008 验收

### Parallel Team Strategy

- 开发 A：US2（workflow/action、api/task）
- 开发 B：US3（notify、workflow/listener），US1 完成后同时启动
- 开发 C（可选）：US4 治理端点与压测准备
- 集成冲突点仅 T024 发起门面（T053 停用检查回合入），通过分支评审串行合入

---

## Notes

- [P] 任务 = 不同文件且不依赖未完成任务
- 每个数据约束以 data-model.md 为唯一权威来源；实现任务中的 `实体.字段` 引用即约束引用，禁止在代码中另行放宽
- 每个任务或逻辑分组完成后提交；提交信息与任务 id 关联
- 任何故事检查点均可停下独立演示
- 避免：模糊任务、同文件并行冲突、破坏故事独立性的跨故事依赖
