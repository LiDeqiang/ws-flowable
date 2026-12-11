# Phase 0 技术研究记录：流程中台基础能力

**日期**：2026-12-08
**关联**：[plan.md](plan.md)、[spec.md](spec.md)

技术上下文无 NEEDS CLARIFICATION 项（基线由宪法锁定）。以下记录关键设计决策、
理由与被否决的替代方案。

## R-01 接入方隔离：复用 Flowable 原生 tenantId

- **决策**：每个接入方分配唯一接入标识，并将其作为 Flowable 原生 `tenantId`
  贯穿流程定义部署、实例发起、任务与历史查询；应用层再以接入方身份做二次校验。
- **理由**：引擎自带按 tenant 过滤的查询 API，隔离能力不依赖自研 SQL；租户标识
  随实例、任务、历史自动传播，审计与轨迹查询天然带隔离维度，满足 FR-003。
- **替代方案**：
  - 全部数据共表、仅靠应用层 WHERE 条件隔离：任何一处遗漏即越权，无法通过
    架构测试兜底，否决。
  - 每接入方独立 schema/数据库：运维成本随接入方数量线性增长，违背简单性原则，
    否决。

## R-02 待办获取的混合模式落地：统一查询门面 + 任务事件推送

- **决策（对应澄清 1）**：平台在 `workflow` 包内封装任务查询门面（底层为引擎
  TaskService/HistoryService 的租户过滤查询），对外暴露按参与者查询待办/已办的
  REST 端点，作为唯一权威数据源；任务监听器在任务创建、取消时写出站事件，接入方
  据此做实时提醒与本地缓存，缓存不一致时以重新查询纠偏。
- **理由**：纯轮询实时性差；纯推送则平台无法保证接入方缓存正确，且违背平台为
  权威来源的澄清结论。混合模式让推送只承担"提醒"职责，正确性由查询兜底。
- **替代方案**：
  - 允许接入方直查引擎 ACT_RU_TASK 表：违反宪法原则二（引擎边界封装），否决。
  - 平台为每个接入方物化一份待办视图：双写一致性问题复杂，且与引擎数据职责重叠，
    否决。

## R-03 标准操作目录：枚举 + 策略模式，节点启停写入 BPMN 扩展元素

- **决策（对应澄清 2）**：以 `TaskAction` 枚举定义 APPROVE（同意）、REJECT
  （驳回）、TRANSFER（转办）、WITHDRAW（撤回）、TERMINATE（终止）五个全局操作，
  每个操作一个策略实现，统一入口按枚举分派；节点级启用/禁用通过 BPMN 扩展元素
  （如 `flowable:property` 或自定义命名空间属性）声明，部署时解析校验，运行时
  未启用操作直接拒绝（FR-027）。
- **理由**：枚举使目录成为编译期受控清单，扩展目录必须改代码并走治理评审
  （FR-028），杜绝流程内私自定义；启停配置随流程定义版本化，符合宪法原则一。
- **替代方案**：
  - 操作配置存独立数据库表：脱离流程定义版本，定义与配置可能错配，否决。
  - 每流程自定义操作名称：语义不统一，正是澄清中被否决的选项 B。

## R-04 自由驳回：引擎原生状态迁移 + 历史活动节点动态计算

- **决策（对应澄清 3）**：可驳回目标列表由历史活动实例查询（本实例实际经过的
  用户任务节点，去重、保序）动态计算，无需建模预声明；执行驳回使用引擎运行时
  状态迁移 API，将当前任务节点迁移到所选历史节点，目标节点重新生成任务；首个
  办理节点（无历史用户任务）不提供驳回；非历史节点目标一律拒绝。
- **理由**：Flowable 6.8.1 的 `runtimeService.createChangeActivityStateBuilder()`
  原生支持单实例内活动节点迁移，保留轨迹与变量，避免自研跳转逻辑；历史查询保证
  目标合法性，满足自由驳回的澄清结论与边界场景。
- **替代方案**：
  - 为每对节点预建驳回连线：自由驳回要求 N² 条连线，模型不可维护，否决。
  - 自研流程指针改写：绕过引擎状态机，历史与变量一致性无法保证，否决。
- **已知约束（写入 tasks 验证项）**：并行分支场景下只允许选择本分支实际经过的
  历史节点；含异步作业的节点迁移行为须有专门引擎测试覆盖。

## R-05 发起幂等：业务单据唯一映射表

- **决策**：新建实例幂等映射表，以（接入方、业务单据标识）为唯一键，记录对应
  流程实例 id。发起逻辑在同一事务内"先查唯一键、再插入、再启动实例"；重复提交
  命中唯一键冲突时返回既有实例 id（FR-005）。
- **理由**：幂等性必须由数据库唯一约束兜底，不能依赖应用层先查后插的竞态判断；
  映射表同时是按业务单据标识查询（FR-006）与审计检索（FR-023）的索引入口。
- **替代方案**：以业务单据标识直接作为引擎 businessKey 并靠引擎查重：引擎不阻止
  同 businessKey 重复启动，无法保证幂等，否决。

## R-06 事件可靠送达：事务发件箱 + 调度重试 + 人工重放

- **决策**：流程事件在业务事务内写入发件箱表（与状态变更同事务，原子提交），
  调度器按指数退避投递 Webhook，超过重试上限置为待人工处理并告警；提供按事件 id
  的手动重放端点（FR-012）。投递携带事件 id，接入方据此去重。
- **理由**：同事务写库保证事件不丢；调度重试与业务事务解耦，避免外部系统故障
  拖垮流程办理；重放与轨迹查询（FR-013）共同构成对账补偿闭环。
- **替代方案**：
  - 事件发生时同步调用 Webhook：外部不可用即办理失败，违背可靠性约束，否决。
  - 引入独立消息中间件：首版规模下增加运维负担，发件箱+数据库调度已满足
    99.9% 送达目标，后续可平滑替换投递通道，否决。

## R-07 身份与候选人：身份提供方抽象 + 网关身份传播

- **决策**：定义 `IdentityProvider` 接口（按用户 id 解析人员、候选组），首版提供
  对接公司统一身份目录的适配器；参与者身份由入口网关注明的传播头带入，平台不
  管理终端用户口令；任务候选人按 BPMN 中的候选人/候选组表达式解析，办理时二次
  校验（FR-008）。
- **理由**：与规格假设（统一身份源）一致；接口抽象使目录实现可替换，符合引擎
  与基础设施可替换的治理取向。
- **替代方案**：平台内置用户与口令体系：与统一身份源重复建设，且超出流程中台
  职责，否决。

## R-08 数据库迁移：Flyway 统管，引擎 DDL 脚本纳入版本化迁移

- **决策**：关闭 Flowable 自动建表/更新（仅本地 H2 测试例外）；将 Flowable
  6.8.1 官方对应 MySQL 的建表 DDL 作为首批 Flyway 脚本纳入 `db/migration`，
  应用表紧随其后；后续引擎升级的 DDL 差异同样以 Flyway 脚本评审上线。
- **理由**：满足宪法"只能通过版本化迁移脚本变更 schema"的硬约束；引擎表与应用
  表在同一迁移历史内，环境重建可重复。
- **替代方案**：保留引擎启动时自动建表：生产环境 schema 变更不受评审，违宪，
  否决。

## R-09 可观测性：MDC + Micrometer，发件箱自带投递指标

- **决策**：监听器与服务层在请求上下文中把流程实例 id、业务单据标识、任务 id
  写入 SLF4J MDC；Micrometer 注册办理耗时、任务积压、发件箱投递成功/重试/待
  重放计数；事件载荷与日志禁止出现密钥与敏感变量（宪法安全约束）。
- **理由**：长生命周期实例的排障依赖统一关联标识；投递指标直接支撑 SC-004/SC-008
  的度量验收。

## R-10 容量与性能假设

- **决策**：规格未给峰值（clarify 中标记为低影响遗留项），首版按 100 TPS、
  500 并发参与者、单实例历史保留百万级设计；服务无状态可水平扩展，压力测试在
  quickstart 验证场景中给出基线。
- **理由**：该规模下单 MySQL 主库 + 连接池即可满足 3 秒查询目标；假设留痕，
  真实压测数据出来后按宪法 PATCH/MINOR 程序修订。

## R-12 数据库基线确定为 MySQL 5.7.44

- **决策**：生产与本地统一使用 MySQL 5.7.44；JDBC 驱动沿用 Connector/J 8.0.33
  （官方声明支持 5.7，驱动类仍为 `com.mysql.cj.jdbc.Driver`）；Testcontainers
  集成测试固定 `mysql:5.7.44` 镜像，避免容器默认 8.0 与目标方言漂移。
- **理由**：用户环境实际基线为 5.7.44；Flowable 6.8.1 官方 DDL 兼容 5.7
  （InnoDB/utf8 语法无 8.0 专有特性），平台表 DDL 同步按 5.7 方言编写，JSON 列
  使用 5.7 原生 JSON 类型。
- **凭证管理**：本地 root 凭证只允许出现在 `application-local.yml`（本机文件），
  主配置仅保留环境变量占位；流程变量、日志、测试夹具中严禁出现凭证（宪法安全约束）。
- **替代方案**：升级到 MySQL 8.0——与用户现有环境不符，被否决。

## R-14 基础层实现期补充决策

1. **接入方密钥改为 AES-GCM 加密存储**：HMAC 验签要求平台可逆取得密钥，
   不可逆哈希不可行。data-model §2.1 与 V2 列相应改为 `secret_cipher(256)`，
   主密钥经 `PWF_SECRET_KEY` 环境变量注入；组件为 `SecretCipher`。
2. **异常类型下沉 domain 层**：`BusinessException`/`ErrorCode` 原放 api 层会让
   workflow 引擎封装反向依赖 api，被 SeparationBoundaryTest 实测拦截；现位于
   `domain.exception`，引擎异常翻译器留在 workflow 包内，api 层只做响应翻译。
3. **H2 测试库固定 1.4.200**：Flowable 6.8.1 的 H2 DDL 使用 `identity` 类型，
   H2 2.x 已移除该语法；通过 `h2.version` 属性覆盖 Spring Boot 托管版本。
4. **过滤器顺序的空库兼容**：`FlywayOrderingConfig` 必须在 `flywayInitializer`
   bean 不存在时（H2 测试 profile）跳过依赖声明，否则测试上下文无法启动。
5. **JPA 只管平台五表**：生产 `ddl-auto=none` 由 Flyway 唯一建表；H2 测试
   profile 用 `create-drop` 仅为平台实体建表，ACT_ 表由 Flowable 自建。
6. **契约 DTO 独立成包**：`contract.dto.*` 与 api 控制器分离。引擎门面需要返回
   实例视图，若 DTO 留在 api 包会触发 workflow→api 违规（架构测试实测拦截）；
   中性契约包让各层共享 DTO 而不破坏依赖方向。
7. **时间戳由 JPA 回调填充**：实体 `@PrePersist/@PreUpdate` 写时间戳，不依赖
   数据库默认值——H2 按实体生成的 DDL 不带 MySQL 的 `current_timestamp` 默认。
8. **Flowable 租户定义匹配**：以 tenantId 发起时，流程定义必须携带相同租户标识
   部署，否则抛 FlowableObjectNotFoundException；公共定义的多租户分发留待 US4。
9. **BPMN 扩展元素的键是元素名不是属性名**：`extensionElements` Map 以
   `property` 为键，属性值在 `BaseElement.attributes` 中按名称取，
   `getAttributeValue(null, ...)` 因命名空间不匹配会取不到；解析器实现见
   ActionExtensionParser。
10. **引擎候选查询拒绝空集合**：`taskCandidateGroupIn(空List)` 直接抛
    FlowableIllegalArgumentException，必须先判空再拼 OR 条件。
11. **H2 串行化下的并发语义**：第二个并发办理未必触发乐观锁，可能直接遇到任务
    已消失（FlowableObjectNotFoundException）；办理门面统一把乐观锁冲突与对象
    消失翻译为 409，保证 FR-009 对调用方的语义稳定。
12. **分页响应用契约包装**：Spring Data PageImpl 的默认 JSON 是
    totalElements/Content 结构，与 openapi 的 {total, items} 不一致，统一经
    PageResponse 转换。
13. **审计租户隔离**：审计表本身无 consumer 列，检索时经 InstanceBiz 映射限定
    实例 id 集合，保证接入方只能读到自己实例的审计。
14. **监听器装配的循环依赖**：引擎配置器需要监听器，监听器又依赖引擎服务，直接
    构造注入形成 BeanCurrentlyInCreationException。解法是监听器内对
    RuntimeService/HistoryService/TaskService 全部用 ObjectProvider 懒解析，
    事件触发时才取服务；配置器同样以 ObjectProvider 取监听器。
15. **6.8.1 无 TASK_CANCELLED 事件**：任务取消只触发用户任务活动的
    ACTIVITY_CANCELLED，监听器据此映射为平台 TASK_CANCELLED 事件。
16. **测试中关闭定时调度**：@Scheduled 作业会在 SpringBootTest 运行期间并发触发，
    抽离 SchedulingConfig 并以 wsflowable.scheduling.enabled 开关控制，测试
    profile 关闭后由用例显式调用作业方法。
17. **共享 H2 上下文的数据卫生**：所有 @SpringBootTest 复用同一内存库，跨类
    遗留的发件箱/接入方数据会污染后续断言；各测试类在 setUp/tearDown 双向清理，
    投递测试在 setUp 额外清空发件箱。手工 new 的调度器无事务代理，测试用
    TransactionTemplate 还原 @Modifying 查询所需事务。
18. **公共定义的多租户共享**：公共流程定义以无租户部署，发起时用
    `fallbackToDefaultTenant()` 让接入方实例复用定义；但实例会继承定义的空租户，
    因此所有按租户过滤的查询（实例/任务/历史）都要改成"本租户 OR 无租户"，
    跨接入方数据隔离改由幂等映射的 consumer 归属关系保证。
19. **部署错误有两套异常体系**：XML 结构错误抛 `flowable.bpmn.exceptions.XMLException`，
    与通用 `FlowableException` 不是同一继承树；部署边界必须同时捕获两者才能统一
    翻译为 400，否则会漏到全局兜底变成 500。
20. **监听器跳过空租户**：无租户的引擎内部流程没有对应接入方，监听器对空白租户
    直接短路，避免发件箱找不到接入方而中断引擎事务。
21. **Flyway 已应用迁移不可再编辑（checksum 防护实战）**：开发期将 V2 的
    `secret_hash(128)` 改为 `secret_cipher(256)` 后，已在本地库应用过的 V2
    校验和（-1983616315）与新文件（1432836511）不一致，启动直接失败；且物理表
    仍保留旧列，单靠 `flyway repair` 改校验和无法修正表结构。本地开发库（仅
    测试数据）采用 DROP/CREATE DATABASE 后让 Flyway 重跑解决。**规则**：迁移一旦
    应用，后续结构变更必须新增 V3+ 脚本，禁止回头改 V1/V2；新成员遇到同类
    checksum mismatch 先确认无重要数据，再重建本地库。

## R-13 Flowable 6.8.1 + MySQL 5.7 启动链实测经验（实现期沉淀）

以下五条均为真实启动验证中踩出的非显而易见约束，后续环境重建必须遵循：

1. **Flyway 锁定 7.15.0**：Flyway 8.x 社区版把 MySQL 5.7 转为 Teams 付费支持
   （启动抛 `FlywayEditionUpgradeRequiredException`），且 8.4 起 MySQL 方言拆出
   flyway-mysql 构件。7.15.0 是社区版支持 5.7 的末代大版本，方言内置于
   flyway-core，通过 `flyway.version` 属性覆盖 Spring Boot 2.7.18 的托管版本。
2. **Flowable 属性是顶层 `flowable.*` 键**：其 `@ConfigurationProperties(prefix=
   "flowable")` 不挂在 `spring` 下；写成 `spring.flowable.*` 会静默不生效。
3. **必须关闭事件注册表**：process starter 传递引入 event-registry 引擎，默认
   经内置 Liquibase 自行建 FLW_EVENT/FLW_CHANNEL 表，旁路 Flyway。同时使用
   `flowable.eventregistry.enabled=false` 与启动类排除
   `EventRegistryAutoConfiguration`、`EventRegistryServicesAutoConfiguration`
   双保险（自定义条件 `@ConditionalOnEventRegistry` 只认真实属性键）。
4. **DDL 按模块化构件组装**：6.8.1 无 all.create.sql，V1 由 15 个模块脚本按
   官方顺序合并（common → identitylink/entitylink/eventsubscription/job/batch
   → task/variable → engine/history → idm identity），共 41 张表；漏 IDM 脚本
   会报 `db version is 5.99.0.0` 的哨兵版本错误。
5. **强制 Flyway 先于引擎**：Spring Boot 不为 Flowable 建立迁移依赖，引擎可能
   先实例化而在空库上失败。`FlywayOrderingConfig` 以 BeanFactoryPostProcessor
   给 processEngine/idmEngine bean 定义追加 `flywayInitializer` 依赖。

## R-11 测试策略与宪法门禁对齐

- **决策**：
  - 单元测试：操作策略、幂等逻辑、事件组装等纯逻辑，不启动引擎；
  - 引擎测试（H2）：每个 BPMN 定义覆盖正常路径、错误/边界事件、定时器、消息、
    决策表全分支，以及 R-04 的驳回/并行/异步专项；
  - 集成测试（Testcontainers MySQL + 桩件 Webhook）：发件箱重试、重放、越权
    隔离、并发办理（FR-009）、OpenAPI 契约一致性；
  - 架构测试（ArchUnit）：仅 `..workflow..` 包可引用 `org.flowable..`，
    `api` 包不得出现引擎实体类型。
- **理由**：把宪法原则二转译为可执行、CI 必跑的测试，而非口头约定。
