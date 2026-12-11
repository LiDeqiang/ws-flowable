# 实施计划：流程中台基础能力（统一流程服务）

**分支**：`001-workflow-platform` | **日期**：2026-12-08 | **规格**：[spec.md](spec.md)

**输入**：来自 `/specs/001-workflow-platform/spec.md` 的功能规格

## 摘要

构建一个面向公司内多业务系统的流程中台 Web 服务：业务系统以接入方身份经统一
REST 契约发起流程、查询状态，参与者经统一查询能力与任务事件推送获取待办，并通过
全局标准操作目录（同意、驳回、转办、撤回、终止）办理任务；平台以 Flowable 引擎
为内核但对其严格封装，流程与业务逻辑彻底分离，流程事件经发件箱模式可靠送达接入方。
总体技术路线见 [research.md](research.md) 的决策记录。

## 技术上下文

**语言/版本**：Java 8（JDK 1.8）

**主要依赖**：

- Spring Boot 2.7.18（兼容 JDK 1.8 与 Flowable 6.8.1 的适配版本，禁止 3.x）
- Flowable 6.8.1（`flowable-spring-boot-starter-process`，BPMN/DMN 引擎）
- springdoc-openapi 1.7.x（OpenAPI 3 契约文档，兼容 SB 2.7/JDK 8）
- Flyway（版本化数据库迁移，由 Spring Boot 2.7 默认依赖版本管理）
- Micrometer + Logback MDC（指标、链路追踪标识与结构化日志）
- 持久化：MySQL 5.7.44（Connector/J 8.0.33 兼容 5.7）；本地与引擎测试使用 H2，
  Testcontainers 集成测试固定 mysql:5.7.44 镜像保持方言一致

**测试**：JUnit 5 + Mockito（单元测试）、Flowable H2 引擎测试（流程验证）、
Testcontainers + MySQL（集成测试）、ArchUnit（架构约束，强制引擎封装边界）

**目标平台**：Linux 服务器，无状态 Web 服务水平扩展，MySQL 主库持久化

**项目类型**：Web 服务（流程能力平台，对内提供 REST 服务与 Webhook 回调）

**性能目标**：按规格 SC-002，95% 的状态查询在 3 秒内返回；按 SC-008，任务事件
99% 在 10 秒内送达；基线容量按 100 TPS、500 并发参与者设计（规格未给峰值，此为
规划假设，列入 research.md）

**约束**：

- 引擎 API 仅允许出现在 `workflow` 封装包内，由 ArchUnit 测试强制
- 接入方数据逻辑隔离，借助 Flowable 原生 `tenantId` 承载接入方标识
- 引擎表与应用表均只能由 Flyway 迁移脚本创建/变更，关闭运行期自动建表
- 所有文档与代码注释使用中文（宪法工程约束）

**规模/范围**：首个版本覆盖规格中 4 个用户故事、FR-001～FR-028 全部需求；不含
终端用户自建界面，仅提供服务端点与管理端治理端点

## 宪法检查

*门禁：Phase 0 研究前检查一次，Phase 1 设计后复检。*

| 宪法原则/约束 | 本计划的落实方式 | 初检 |
|---------------|------------------|------|
| 一、流程定义作为受版本管理的源代码制品 | BPMN/DMN 存放于 `src/main/resources/processes/` 经仓库评审，部署走流水线；利用引擎原生定义版本，在途实例自动绑定旧版本（FR-014/015） | 通过 |
| 二、引擎边界封装与契约优先的 API | 引擎服务仅在 `workflow` 包内调用；ArchUnit 测试禁止其他包引用 `org.flowable`；先产出 OpenAPI 契约，控制器只交换 DTO | 通过 |
| 三、测试先行（不可协商） | 任务分解按红—绿—重构组织，单元/引擎测试先于实现；CI 门禁在 quickstart 与 tasks 中固化 | 通过 |
| 四、流程验证与集成测试 | 每个 BPMN 变更配 H2 引擎测试覆盖正常/异常/边界事件与决策分支；外部系统用 Testcontainers 与桩件 | 通过 |
| 五、可观测性、版本管理与简单性 | MDC 携带实例 id/业务键/任务 id，Micrometer 指标，发件箱重试指标；语义化版本；驳回复用引擎原生状态迁移而非自研流程机 | 通过 |
| 工程约束：技术栈基线 | 严格使用 JDK 1.8、Flowable 6.8.1、Spring Boot 2.7.18、Maven、MySQL | 通过 |
| 工程约束：数据库与迁移 | Flyway 统一管理，引擎官方 DDL 纳入迁移脚本，关闭自动 schema 更新 | 通过 |
| 工程约束：中文文档与注释 | 本计划及全部制品、代码注释中文撰写，标识符保留英文 | 通过 |
| 工程约束：安全 | 接入方凭证认证、网关传播的参与者身份校验、按接入方隔离、密钥不入库不入日志 | 通过 |
| 工程约束：可靠性 | 异步作业与通知重试幂等；外部调用超时与退避重试；发件箱保证事件不丢 | 通过 |

**初检结论**：无违例，无需复杂度豁免。Phase 1 后复检见文末。

## 项目结构

### 文档（本功能）

```text
specs/001-workflow-platform/
├── plan.md              # 本文件（/speckit-plan 输出）
├── research.md          # Phase 0 输出：技术决策记录
├── data-model.md        # Phase 1 输出：数据模型与状态机
├── quickstart.md        # Phase 1 输出：端到端验证指南
├── contracts/           # Phase 1 输出：对外契约
│   ├── openapi.yaml         # 平台 REST 服务契约
│   └── event-webhook.yaml   # 出站事件 Webhook 载荷契约
├── checklists/
│   └── requirements.md  # 规格质量检查清单
└── tasks.md             # Phase 2 输出（由 /speckit-tasks 生成，本命令不创建）
```

### 源代码（仓库根目录）

```text
ws-flowable/
├── pom.xml
├── src/main/java/com/company/wsflowable/
│   ├── api/             # REST 控制器、请求/响应 DTO、异常翻译
│   ├── application/     # 应用服务：发起、查询、操作编排（不含引擎 API）
│   ├── workflow/        # 唯一允许依赖 Flowable 引擎的封装包
│   │   ├── engine/          # 引擎服务门面（部署、发起、查询、状态迁移）
│   │   ├── action/          # 标准操作目录枚举与各操作策略实现
│   │   └── listener/        # 任务/流程事件监听器，写出站事件与审计
│   ├── domain/          # 领域模型、仓储接口、接入方与幂等映射
│   ├── identity/        # 身份提供方抽象（统一身份目录适配）
│   ├── notify/          # 发件箱、Webhook 投递、退避重试、人工重放
│   ├── audit/           # 审计记录写入与多维检索
│   └── config/          # 引擎、安全（ConsumerAuthFilter + AdminAuthFilter）、Flyway、可观测性集中配置
├── src/main/resources/
│   ├── processes/       # 版本化 BPMN/DMN 定义
│   ├── db/migration/    # Flyway 脚本（应用表 + 引擎官方 DDL）
│   └── application.yml
└── src/test/java/com/company/wsflowable/
    ├── unit/            # 单元测试（不启动引擎）
    ├── engine/          # 流程引擎测试（H2，BPMN/DMN 全路径验证）
    ├── integration/     # 集成测试（Testcontainers MySQL + 桩件接入方）
    └── arch/            # ArchUnit 架构约束测试
```

**结构决策**：采用单 Maven 工程 + 分层包结构，而非多模块。理由：首个版本只有一个
可部署服务，模块拆分只会增加构建复杂度；引擎封装这一真正的强约束用包边界
（`workflow`）加 ArchUnit 测试强制，比 Maven 模块更轻且同样不可绕过。若未来出现
第二个部署物（如独立管理端），再按宪法修订程序评估模块拆分。

## 复杂度跟踪

> 仅当宪法检查存在需说明的违例时填写。

无：初检全部通过，无豁免项。

## Phase 1 后宪法复检

| 检查项 | 复检结论 |
|--------|----------|
| 契约先行 | `contracts/openapi.yaml` 已先于代码定义全部端点与 DTO，控制器不得出现引擎实体 |
| 引擎封装可测试化 | ArchUnit 规则已在 quickstart 中定义为必跑测试：仅 `..workflow..` 可引用 `org.flowable..` |
| 流程/业务分离 | 数据模型中平台自有表仅含路由变量与流程事实，无业务明细表；业务能力依赖仅以 Webhook/回调接口存在 |
| 在途实例兼容 | 数据模型明确流程定义原生版本机制，不做破坏性数据迁移 |
| 可观测性 | 发件箱、审计、MDC 字段均进入 data-model 与契约，验证路径写入 quickstart |

**复检结论**：通过，设计产物与宪法无冲突。
