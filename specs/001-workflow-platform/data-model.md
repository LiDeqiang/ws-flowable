# 数据模型：流程中台基础能力

**日期**：2026-12-08
**关联**：[spec.md](spec.md)、[research.md](research.md)、[contracts/openapi.yaml](contracts/openapi.yaml)

## 1. 模型总览

平台数据分两类：

1. **平台自有表（`pwf_` 前缀）**：接入方、幂等映射、发件箱、审计等平台治理数据，
   由 Flyway 脚本创建。
2. **Flowable 引擎原生表（`ACT_` 前缀）**：流程定义、实例、任务、历史等流程事实，
   由引擎官方 DDL（纳入 Flyway）创建，应用代码只经引擎 API 访问，严禁手写 SQL
   操作（宪法原则二）。

平台不保存业务明细数据；流程变量仅保存规格定义的"路由数据"（见 §5）。

## 2. 平台自有实体

### 2.1 接入方 `pwf_consumer`

| 字段 | 类型（逻辑） | 约束与说明 |
|------|--------------|------------|
| id | 长整型主键 | 内部主键 |
| consumer_key | 字符串(64) | 唯一，接入标识，同时作为引擎 tenantId |
| secret_cipher | 字符串(256) | 接入方密钥以 AES-GCM 加密存储（HMAC 验签需要可逆取得密钥，故不能用不可逆哈希）；主密钥经环境变量注入，严禁明文密钥入库或入日志 |
| name | 字符串(128) | 接入系统名称，非空 |
| notify_url | 字符串(256) | 事件 Webhook 接收地址，须为 https |
| status | 枚举 | `ENABLED` / `DISABLED`，停用后拒绝一切调用（FR-001/002） |
| created_at / updated_at | 时间戳 | 审计时间 |

关系：一个接入方拥有多个流程实例映射（1:N）、多条发件箱事件（1:N）。

校验规则：`consumer_key` 全局唯一；`status=DISABLED` 时认证层直接拒绝；
`notify_url` 变更不影响已在队列中的事件投递目标（按入队时地址投递，重放时可
选用新地址，该取舍在 tasks 中以测试固定）。

### 2.2 实例幂等映射 `pwf_instance_biz`

| 字段 | 类型（逻辑） | 约束与说明 |
|------|--------------|------------|
| id | 长整型主键 | |
| consumer_id | 长整型外键 | 归属接入方 |
| biz_no | 字符串(128) | 业务单据标识 |
| process_instance_id | 字符串(64) | 引擎实例 id |
| process_def_key | 字符串(64) | 发起时的流程定义标识 |
| created_at | 时间戳 | |

约束：**唯一键 `(consumer_id, biz_no)`**——发起幂等的最终兜底（R-05）；重复提交
命中唯一键时返回既有 `process_instance_id`，不新建实例（FR-005）。同时支撑按业务
单据标识查询（FR-006）与审计多维检索（FR-023）。

### 2.3 事件发件箱 `pwf_event_outbox`

| 字段 | 类型（逻辑） | 约束与说明 |
|------|--------------|------------|
| id | 长整型主键 | |
| event_id | 字符串(64) | 唯一，事件幂等标识，接入方据此去重 |
| consumer_id | 长整型外键 | 投递目标接入方 |
| process_instance_id | 字符串(64) | 关联实例 |
| biz_no | 字符串(128) | 冗余业务单据标识，使接入方免回查定位（FR-011） |
| event_type | 枚举 | `INSTANCE_STARTED` / `ACTIVITY_CHANGED` / `TASK_CREATED` / `TASK_CANCELLED` / `TASK_COMPLETED` / `INSTANCE_COMPLETED` / `INSTANCE_TERMINATED` / `TASK_ORPHANED` |
| payload | 文本（JSON） | 事件载荷，结构见 event-webhook.yaml |
| status | 枚举 | `PENDING` / `RETRYING` / `DELIVERED` / `MANUAL_REPLAY` |
| retry_count | 整型 | 已重试次数，默认 0 |
| next_retry_at | 时间戳 | 退避后的下次投递时间 |
| last_error | 文本 | 最近一次失败原因，截断存储 |
| created_at / delivered_at | 时间戳 | 入队与送达时间 |

校验：事件与对应流程状态变更在**同一数据库事务**写入（R-06）；`event_id` 唯一；
超过重试上限转为 `MANUAL_REPLAY` 并触发告警，不得删除记录。

> TASK_ORPHANED 事件的 `consumer_id` 取实例所属接入方（非空），随发件箱正常
> 投递；面向管理员的告警不经本表，由 `pwf_audit_log` 记录与 Micrometer 告警指标
> 承载（FR-029）。

### 2.4 审计记录 `pwf_audit_log`

| 字段 | 类型（逻辑） | 约束与说明 |
|------|--------------|------------|
| id | 长整型主键 | |
| process_instance_id | 字符串(64) | 关联实例，索引 |
| biz_no | 字符串(128) | 业务单据标识，索引 |
| operator_id | 字符串(64) | 操作人（参与者或接入方），索引 |
| action | 字符串(32) | 标准操作目录枚举值或管理动作 |
| detail | 文本（JSON） | 操作内容快照（意见、转办目标、驳回目标等） |
| occurred_at | 时间戳 | 操作时间，索引 |

约束：只追加、不提供更新与删除接口（不可篡改，FR-022）；支持按实例 id、业务单据
标识、操作人三维检索（FR-023）；越权尝试同样落审计（用户故事 2 验收场景 2）。

## 3. 引擎原生实体（仅引用，不拥有）

| 引擎概念 | 原生表（代表） | 平台使用方式 |
|----------|----------------|--------------|
| 流程定义 | `ACT_RE_PROCDEF` / `ACT_RE_DEPLOYMENT` | 部署产生新版本，定义键 + tenantId + 版本号唯一；停用标记存于平台扩展表（见 §3.1） |
| 流程实例 | `ACT_RU_EXECUTION` / `ACT_HI_PROCINST` | 发起时携带 tenantId 与 businessKey（= biz_no） |
| 任务 | `ACT_RU_TASK` / `ACT_HI_TASKINST` | 待办查运行时表、已办查历史表，均经封装门面 |
| 历史活动 | `ACT_HI_ACTINST` | 自由驳回的可选节点来源（实际经过的用户任务，R-04） |
| 流程变量 | `ACT_RU_VARIABLE` / `ACT_HI_VARINST` | 仅存放路由数据，按 §5 契约约束 |

### 3.1 流程定义停用标记 `pwf_process_def_state`

引擎本身无"停用定义但保留在途实例"的状态，故新增轻量表：

| 字段 | 说明 |
|------|------|
| process_def_key | 流程定义标识 |
| tenant_id | 接入方标识（公共定义为统一平台租户） |
| enabled | 布尔，false 时拒绝新发起（FR-016），在途实例不受影响 |
| updated_by / updated_at | 治理留痕 |

节点级标准操作启停不建表，使用 BPMN 扩展元素随定义版本化（R-03）。

## 4. 关键实体关系

```text
pwf_consumer 1──N pwf_instance_biz N──1 引擎流程实例(ACT_RU_EXECUTION)
                     │                          │
                     │                          ├──1:N 任务(ACT_RU_TASK) ── 办理 ──> pwf_audit_log
                     │                          └──1:N 历史活动(ACT_HI_ACTINST) ── 驳回目标计算
                     │
                     └────────────── N:1 ────────── pwf_event_outbox（按 consumer 投递）
```

- 一个接入方发起多个实例；一个业务单据在一个接入方下至多对应一个实例（唯一键）。
- 一个实例产生多条任务、多条审计、多条出站事件。
- 流程定义与接入方为 N:N 逻辑关系：公共定义可被多接入方复用（FR-021 验收基础）。

## 5. 路由数据（流程变量）契约

- 变量集合在流程定义中显式声明，类型限定为基本类型与受控 JSON 结构；未声明变量
  拒绝写入。
- 严禁写入：业务明细大对象、密钥、个人敏感信息（宪法数据约束）；大载荷以业务
  单据标识引用，由接入方自持。
- 变量命名全局规范：蛇形小写英文（标识符保留英文，注释中文）。

## 6. 状态机

### 6.1 流程实例状态

```text
(发起) ──> RUNNING ──正常结束──> COMPLETED
              │
              ├──标准操作 TERMINATE──> TERMINATED（关闭全部任务，发 TASK_CANCELLED 与 INSTANCE_TERMINATED）
              └──技术异常/暂停────> SUSPENDED（引擎原生挂接，恢复后回 RUNNING；孤儿任务检测见 FR-029）
```

### 6.2 任务状态

```text
TASK_CREATED ──> CLAIMED（可选签收）──> TASK_COMPLETED（同意/驳回/转办/撤回驱动流转）
      │                                     
      ├──实例终止或上游变化──> TASK_CANCELLED（推送取消事件，接入方缓存清理）
      ├──无候选人任务──周期检测（不迁移节点、任务状态不变）──> 审计留痕 + 告警指标 + TASK_ORPHANED 事件（FR-029）
      └──转办──> 原任务 CANCELLED + 新任务 CREATED（接收人），节点不变，双条审计留痕
```

并发办理约束（FR-009）：同一任务的两个完成请求，引擎乐观锁仅放行第一个，第二个
翻译为"任务已被处理"错误；集成测试固定该行为。

### 6.3 出站事件状态

```text
PENDING ──调度投递成功──> DELIVERED
   │
   ├──可恢复失败──> RETRYING（指数退避，retry_count 递增）──> DELIVERED
   └──超过重试上限──> MANUAL_REPLAY（告警 + 人工重放端点）──> DELIVERED
```

### 6.4 标准操作适用性矩阵

| 操作 | 前置条件 | 不满足时行为 |
|------|----------|--------------|
| 同意 APPROVE | 操作人是任务候选人且节点启用该操作 | 拒绝并审计越权/不支持 |
| 驳回 REJECT | 存在本实例历史用户任务节点；节点启用该操作 | 首节点不展示；非法目标拒绝（边界场景） |
| 转办 TRANSFER | 节点启用；目标人存在于身份目录 | 目标不存在则拒绝 |
| 撤回 WITHDRAW | 后续节点任务尚无任何人办理；发起人或上一办理人发起 | 已办理则拒绝并提示（边界场景） |
| 终止 TERMINATE | 操作人具备实例终止权限且节点启用 | 拒绝，不产生部分流转 |

## 7. 数据保留与合规

- 引擎历史与审计记录默认保留期按公司数据保留政策执行（首版假设：在线保留 2 年，
  其后归档，具体期限留待政策确认后以 PATCH 修订）。
- 发件箱事件送达后保留 90 天供对账，超期由归档任务清理，清理不影响审计记录。
- 所有表结构变更只能经 Flyway 版本化脚本（宪法工程约束）。
