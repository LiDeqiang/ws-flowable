# ws-flowable 流程中台

面向公司内各业务系统提供流程服务的中台 Web 服务：业务系统以接入方身份经统一
REST 契约发起流程、查询状态、接收事件、办理人工任务，平台本身不承载任何业务
判定逻辑（流程与业务严格分离）。

## 技术基线（宪法锁定）

- JDK 1.8、Flowable 6.8.1、Spring Boot 2.7.18、Maven
- MySQL 5.7.44（Flyway 7.15.0 社区版迁移；H2 1.4.200 仅用于引擎测试）
- 完整决策链与启动经验见 `specs/001-workflow-platform/research.md`

## 本地启动前置

1. 本机 MySQL 5.7.44 可达，连接信息写入 `application-local.yml`（不提交真实凭证）
2. 环境变量：`PWF_SECRET_KEY`（Base64 32 字节主密钥）、`PWF_ADMIN_TOKEN`（管理令牌）
3. 执行 `mvn clean verify`，Flyway 自动完成 41 张引擎表 + 5 张平台表初始化

## 常用命令

| 目的 | 命令 |
|------|------|
| 全量构建与测试 | `mvn clean verify` |
| 仅单元/引擎测试 | `mvn test` |
| 本地启动（local profile） | `mvn spring-boot:run -Dspring-boot.run.profiles=local` |

## 架构要点

- **引擎封装**：仅 `workflow` 包可引用 Flowable，ArchUnit 双测试类强制边界
- **租户隔离**：接入方标识即引擎 tenantId；公共定义无租户部署，经
  `fallbackToDefaultTenant` 共享，数据隔离由平台幂等映射归属保证
- **可靠事件**：事务发件箱 + 指数退避重试 + 人工重放，八类标准事件
- **标准操作目录**：同意/驳回/转办/撤回/终止五枚举，自由驳回按历史节点动态计算
- **安全**：接入方 HMAC-SHA256 签名、管理端 Bearer 令牌、密钥 AES-GCM 加密存储

## 目录导航

- 规格与设计：`specs/001-workflow-platform/`（spec/plan/data-model/contracts/quickstart）
- 数据库迁移：`src/main/resources/db/migration/`
- 流程定义：`src/main/resources/processes/`
- 分离评审检查单：`specs/001-workflow-platform/checklists/separation-review.md`

所有文档与代码注释使用中文，技术标识符保留英文。
