# ws-flowable 流程中台

面向公司内各业务系统提供流程服务的中台 Web 服务：业务系统以接入方身份经统一
REST 契约发起流程、查询状态、接收事件、办理人工任务，平台本身不承载任何业务
判定逻辑（流程与业务严格分离）。

## 技术基线（宪法锁定）

- JDK 1.8、Flowable 6.8.1、Spring Boot 2.7.18、Maven
- MySQL 5.7.44（Flyway 7.15.0 社区版迁移；H2 1.4.200 仅用于引擎测试）
- 完整决策链与启动经验见 `specs/001-workflow-platform/research.md`

## 本地启动前置

1. 准备一个可访问的 MySQL 5.7.44 实例（本地开发默认连接 `localhost:3306`，远程实例修改配置中的地址即可）
2. 复制本地配置模板并填入数据库信息（该文件已被 .gitignore 忽略，不会提交真实凭证）：
   ```bash
   cp src/main/resources/application-local.yml.example src/main/resources/application-local.yml
   ```
   其中 `secret-key` 与 `admin-token` 的生成方法见下文
   [安全密钥生成与配置](#安全密钥生成与配置secret-key--admin-token) 章节；
   模板注释中给出的固定值仅供本地开发快速启动，不得用于任何共享环境。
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
  -H "Authorization: Bearer <你的 admin-token>" \
  -H "Content-Type: application/json" \
  -d '{"name":"测试系统","notifyUrl":"https://example.com/callbacks/ws-flowable"}'
```

其中 `<你的 admin-token>` 的取值规则：

- **local profile**：就是 `application-local.yml` 中 `wsflowable.security.admin-token`
  配置的值。若沿用模板默认值，此处填 `local-admin-token`；若按
  [安全密钥生成与配置](#安全密钥生成与配置secret-key--admin-token) 章节生成了自己的令牌，
  则填你生成的值。
- **prod 等其他 profile**：取环境变量 `PWF_ADMIN_TOKEN` 的值。

令牌由 `AdminAuthFilter` 与配置值做常量时间比较，不匹配时返回 401。

以上 curl 示例以 bash 语法为准；Windows cmd/PowerShell 下需按对应 shell 规则调整换行与 JSON 引号转义。

## 安全密钥生成与配置（secret-key / admin-token）

`application.yml` 中两个安全配置项的性质与获取方式不同：

| 配置项 | 用途 | 格式要求 | 来源 |
|--------|------|----------|------|
| `wsflowable.security.secret-key` | AES-GCM 主密钥，加密数据库中接入方密钥（`secret_cipher` 列） | Base64 编码、解码后**恰好 32 字节**（AES-256） | 随机生成，禁止人为指定弱口令 |
| `wsflowable.security.admin-token` | 管理端 `/admin/**` 接口的 Bearer 令牌（AdminAuthFilter 校验） | 任意非空字符串，建议足够长的随机串 | 随机生成 |

### 生成 secret-key（32 字节 → Base64）

任选一种当前环境可用的方式，输出即为可填入配置的 Base64 主密钥。

**方式一：Python 3（需已安装 Python）**

```bash
python -c "import base64,os;print(base64.b64encode(os.urandom(32)).decode())"
```

**方式二：OpenSSL（Linux/macOS 通常自带，Windows 可安装 Git Bash 或 OpenSSL）**

```bash
openssl rand 32 | base64
```

**方式三：纯 Java（项目必带 JDK，无其他依赖时的兜底方案，全平台通用）**

新建临时文件 `GenKey.java`，内容如下：

```java
import javax.crypto.KeyGenerator;
import java.util.Base64;

public class GenKey {
    public static void main(String[] args) throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        System.out.println(Base64.getEncoder().encodeToString(generator.generateKey().getEncoded()));
    }
}
```

编译运行后输出即为主密钥：

```bash
javac GenKey.java && java GenKey
```

校验生成结果解码后确为 32 字节（不满足会在 SecretCipher 初始化时报错）：

```bash
python -c "import base64;print(len(base64.b64decode('<上一步输出>')))"   # 必须输出 32
```

无 Python 时可用 OpenSSL 校验：`echo '<上一步输出>' | base64 -d | wc -c` 应输出 32。

### 生成 admin-token

任意高强度随机串即可，下列命令任选其一：

```bash
# Python 3
python -c "import secrets;print(secrets.token_urlsafe(32))"

# OpenSSL
openssl rand -base64 32 | tr -d '/+='
```

### 配置方式

**本地开发**：写入 `application-local.yml`（已被 .gitignore 忽略，不入库）

```yaml
wsflowable:
  security:
    secret-key: <Base64 的 32 字节主密钥>
    admin-token: <管理令牌>
```

**生产环境**：用环境变量注入，不写入任何配置文件（application.yml 已留占位）

```bash
export PWF_SECRET_KEY="<Base64 的 32 字节主密钥>"
export PWF_ADMIN_TOKEN="<管理令牌>"
```

### 三条安全红线

1. **secret-key 上线后不可更换**：它加密了存量 `secret_cipher`，更换会导致历史接入方密钥无法解密；轮换须走"解密-重加密"专项流程
2. **真实值禁止提交 git**：只进 `application-local.yml` 或环境变量/密钥管理系统（Vault、K8s Secret 等）
3. **admin-token 可随时更换**：仅为访问令牌、不涉及加密数据，泄露后改环境变量重启即可生效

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
- **停止服务**：Maven 方式按 `Ctrl+C`；jar 方式先用 `jps -l` 按主类
  `WsFlowableApplication` 定位进程 ID，再结束进程——
  Windows 执行 `taskkill /PID <pid> /F`，Linux/macOS 执行 `kill <pid>`。
  注意 spring-boot:run 的 fork 子进程需用 jps 按主类名定位，不能只杀 Maven 包装进程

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
