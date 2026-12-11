# ws-flowable 流程中台

面向公司内各业务系统提供流程服务的中台 Web 服务：业务系统以接入方身份经统一
REST 契约发起流程、查询状态、接收事件、办理人工任务，平台本身不承载任何业务
判定逻辑（流程与业务严格分离）。

## 技术基线（宪法锁定）

- JDK 1.8、Flowable 6.8.1、Spring Boot 2.7.18、Maven
- MySQL 5.7.44（Flyway 7.15.0 社区版迁移；H2 1.4.200 仅用于引擎测试）
- 完整决策链与启动经验见 `specs/001-workflow-platform/research.md`

## 本地启动前置

1. 本机 MySQL 5.7.44 运行在 `localhost:3306`
2. 复制本机配置模板并填入数据库信息（该文件已被 .gitignore 忽略，不提交真实凭证）：
   ```bash
   cp src/main/resources/application-local.yml.example src/main/resources/application-local.yml
   ```
   local profile 已内置开发用固定密钥与管理令牌（`local-admin-token`），无需额外环境变量。
3. 首次启动时 Flyway 自动建库 `ws_flowable` 并完成 41 张引擎表 + 5 张平台表初始化

## 三种启动方式

### 方式一：Maven 命令（开发调试推荐）

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

看到 `Started WsFlowableApplication` 即成功（首次约 60 秒，含 Flyway 迁移）。

### 方式二：可执行 jar（部署/验证用）

```bash
# 打包（spring-boot-maven-plugin 生成 fat jar）
mvn clean package -DskipTests

# 指定 profile 启动
java -jar target/ws-flowable-1.0.0-SNAPSHOT.jar --spring.profiles.active=local
```

### 方式三：IDE

运行主类 `com.company.wsflowable.WsFlowableApplication`，在运行配置中加程序参数：

```
--spring.profiles.active=local
```

或设置环境变量 `SPRING_PROFILES_ACTIVE=local`。

## 启动后验证

| 检查项 | 地址 |
|--------|------|
| 健康检查 | http://localhost:8080/actuator/health |
| 接口文档 | http://localhost:8080/swagger-ui/index.html |
| OpenAPI 描述 | http://localhost:8080/v3/api-docs |

冒烟测试（管理端注册接入方）：

```bash
curl -X POST http://localhost:8080/admin/consumers \
  -H "Authorization: Bearer local-admin-token" \
  -H "Content-Type: application/json" \
  -d '{"name":"测试系统","notifyUrl":"https://example.com/callbacks/ws-flowable"}'
```

Windows cmd 下换行符与 JSON 引号按 cmd 语法调整。

## 生产环境启动（不使用 local profile）

经环境变量注入配置（主配置 application.yml 已留占位）：

```bash
export SPRING_PROFILES_ACTIVE=prod
export PWF_SECRET_KEY=<Base64 编码的 32 字节主密钥>
export PWF_ADMIN_TOKEN=<管理令牌>
export PWF_DB_USERNAME=<数据库用户>
export PWF_DB_PASSWORD=<数据库密码>
java -jar target/ws-flowable-1.0.0-SNAPSHOT.jar
```

## 常用命令

| 目的 | 命令 |
|------|------|
| 全量构建与测试 | `mvn clean verify` |
| 仅单元/引擎测试 | `mvn test` |
| 打包可执行 jar | `mvn clean package -DskipTests` |
| 本地启动（local profile） | `mvn spring-boot:run -Dspring-boot.run.profiles=local` |

## 常见问题

- **密钥初始化失败**：未激活 local profile 且未设置 `PWF_SECRET_KEY`，按上述方式激活
- **端口占用**：加 `--server.port=9090` 或修改 application.yml
- **连不上数据库**：检查 MySQL 服务与 application-local.yml 的账号密码
- **Flyway checksum mismatch（迁移校验和不匹配）**：说明本地库应用过旧版迁移脚本，
  而脚本后来被修改。本地开发库确认无重要数据后重建即可：
  `DROP DATABASE ws_flowable; CREATE DATABASE ws_flowable DEFAULT CHARACTER SET utf8mb4;`
  再重启应用让 Flyway 重跑。生产环境严禁重建，必须新增版本化迁移脚本。
- **停止服务**：Maven 方式按 `Ctrl+C`；jar 方式用 `jps` 找进程后 `taskkill /PID <pid>`
  （spring-boot:run 的 fork 子进程需用 jps 按主类名定位，不能只杀 Maven 包装进程）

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
