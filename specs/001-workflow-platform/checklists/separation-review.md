# 流程/业务分离评审检查单

**功能**：流程中台基础能力（001-workflow-platform）
**用途**：每次涉及流程定义、引擎封装、回调接口、变量模型的 PR 必须逐条核对；
合规评审（T062）与后续 PR 模板固定引用本检查单。
**关联**：宪法原则一/二/五、规格 FR-018～FR-021、架构测试 SeparationBoundaryTest。

## FR-018 平台不承载业务规则判定

- [ ] 代码中不存在按具体业务系统（报销/采购/合同等）分支的判断逻辑
- [ ] 流程走向只由接入方提交的路由变量与 BPMN 网关决定，平台不解释业务含义
- [ ] `workflow` 包不依赖 `api` 适配层（ArchUnit `workflowMustNotDependOnApiLayer`）
- [ ] 业务条件如何反应完全由接入方系统决定，平台仅透传事实

## FR-019 仅保存最小路由数据

- [ ] 新增流程变量已在 `RouteVariableWhitelist` 白名单声明，未声明变量会被拒绝
- [ ] 变量仅允许基本类型，无嵌套对象/集合
- [ ] 变量中不包含业务明细大载荷、密钥、个人敏感信息
- [ ] 大载荷以业务单据标识符引用，由接入方自持（data-model.md §5）

## FR-020 业务能力只经回调获取

- [ ] 需要业务系统配合的能力（单据校验等）只通过 `ConsumerCallbackClient` 回调
- [ ] 平台内没有内嵌任何业务处理逻辑或业务系统 SDK
- [ ] 回调均设置显式超时，失败不产生状态不明的实例
- [ ] `workflow` 包不依赖 `notify` 的具体投递实现（ArchUnit
      `workflowMustNotDependOnNotifyImplementations`）

## FR-021 公共流程定义复用准入

- [ ] 进入公共目录的流程定义不包含单一业务系统专属规则
- [ ] 代码库中不存在以具体业务系统命名的包或类（ArchUnit
      `noBusinessSystemSpecificPackages`：expense/purchase/contractmgmt/oa/hr/crm）
- [ ] 节点级操作启停通过 BPMN 扩展元素声明，无独立配置表
- [ ] 新增标准操作走 `TaskAction` 枚举修改与治理评审，未在流程定义中私自定义

## 引擎边界（宪法原则二）

- [ ] 仅 `workflow` 包引用 `org.flowable` 类型（启动类装配例外已显式豁免）
- [ ] `api` 层 DTO 不出现引擎实体；控制器不直接依赖仓储
- [ ] 引擎运行时服务（含流程变量 API）只在 `workflow` 包触达
- [ ] schema 变更只经 Flyway 版本化脚本，无 Liquibase/ddl-auto 旁路

## 评审结论

| 项目 | 结果 | 证据 |
|------|------|------|
| FR-018 | 通过 | SeparationBoundaryTest + 代码评审 |
| FR-019 | 通过 | RouteVariableWhitelist + StartInstanceEngineTest |
| FR-020 | 通过 | ConsumerCallbackClient + 架构规则 |
| FR-021 | 通过 | 命名包扫描 + ActionExtensionParser |
| 引擎边界 | 通过 | EngineBoundaryTest 4 条规则 |

评审人：__________ 日期：__________
