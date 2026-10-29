# Last War Java Server

基于 Java 实现的 Last War 游戏服务器，包含 LoginServer（登录）、GateServer（网关）、SceneServer（场景/战斗）、CentralServer（中心）、BalanceServer（负载均衡）以及 RobotClient（机器人客户端）。

- Java 21（大量使用虚拟线程）
- Spring Boot 3.2.8 / Spring Cloud 2023.0.6 / Spring Cloud Alibaba 2023.0.1.2
- Netty 4.1.115.Final（所有服务器间通信均为 Netty TCP + protobuf）
- Nacos 2.5.2（服务发现，**强制依赖**）
- Maven 3.9.9（无 mvnw）

## 模块结构

| 模块 | 说明 |
| --- | --- |
| **common** | 公共模块：proto 协议定义、Netty 编解码、消息分发框架、虚拟线程网络基类、Nacos 注册/发现 |
| **login-server** | 登录服务器，处理用户认证与令牌管理 |
| **gate-server** | 网关服务器，客户端唯一入口，负责连接管理与消息路由 |
| **scene-server** | 场景服务器，游戏战斗核心（最大的模块） |
| **central-server** | 中心服务器，持久化、排行榜、匹配与战斗结算 |
| **balance-server** | 负载均衡服务器，向客户端下发可用服务器列表 |
| **robot-client** | 机器人客户端，模拟 Unity 客户端发送各类游戏操作消息 |
| **all-in-one** | 聚合模块，单 JVM 启动所有服务；用 SQLite + Caffeine 替代 MySQL + Redis，便于开发调试 |
| **integration-test** | 集成测试模块（当前为空壳，只有 pom，无测试代码） |

## 环境要求

1. **JDK 21**。代码使用虚拟线程（`Thread.ofVirtual()`），`pom.xml` 固定 `source/target=21`。
   若本机默认 `JAVA_HOME` 指向 Java 8/11/17，构建会直接失败，需先切换：

   ```bash
   # Windows (Git Bash)
   export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"
   ```

2. **Nacos 服务运行中**。所有服务器之间的寻址全部通过 Nacos 完成，已无静态 host/port 兜底；
   `spring.cloud.nacos.discovery.enabled=false` 时启动会直接抛 `IllegalStateException`。
   默认地址 `127.0.0.1:8848`、命名空间 `lastwar`，可用环境变量覆盖：
   `NACOS_SERVER_ADDR` / `NACOS_NAMESPACE` / `NACOS_GROUP` / `NACOS_REGISTER_ENABLED` / `NACOS_IP`。

## 快速开始

### 1. 编译

```bash
# 全量构建并安装到本地仓库（跳测试）
mvn clean install -DskipTests

# 只编译单个模块及其依赖
mvn -pl scene-server -am clean compile -DskipTests
```

仓库根目录提供了 `run_mvn_all_install.bat`（全量）与 `run_mvn_scene_compile.bat`（仅 scene-server）。

> 注意：`-DskipTests` 会激活 root pom 的 `skip-tests-fully` profile，连带设置 `maven.test.skip=true`，
> 测试代码也不会编译。若要跑测试，不要带该参数。

### 2. 启动（推荐：all-in-one）

开发调试只需一个 Java 进程，无需外部 MySQL / Redis：

```bash
java -jar all-in-one/target/all-in-one-1.0.0.jar --spring.profiles.active=dev-all-in-one --spring.main.allow-bean-definition-overriding=false
```

Windows 下可直接双击根目录的 `run-all-in-one.bat`。

### 3. 启动（独立部署）

启动脚本位于 **`scripts/cmd/`**（不在仓库根目录）：

```bash
# Windows，在仓库根目录执行
scripts/cmd/start-login-server.bat
scripts/cmd/start-gate-server.bat
scripts/cmd/start-scene-server.bat
scripts/cmd/start-central-server.bat
scripts/cmd/start-balance-server.bat
scripts/cmd/start-test-client.bat      # 实际启动的是 robot-client
scripts/cmd/start-all.bat              # 一次性启动全部

# Linux/Mac，进入各模块目录
cd scene-server && mvn spring-boot:run
```

各模块主类：

| 模块 | 主类 | HTTP | Netty TCP |
| --- | --- | --- | --- |
| login-server | `com.gzc.just.play.last.war.loginserver.LoginServerApplication` | 8080 | 30001 |
| gate-server | `com.gzc.just.play.last.war.gateserver.GateServerApplication` | 8082 | 40001 |
| scene-server | `com.gzc.just.play.last.war.sceneserver.SceneServerApplication` | 8083 | 50001 |
| central-server | `com.gzc.just.play.last.war.centralserver.CentralServerApplication` | 8084 | 60001 |
| balance-server | `com.gzc.just.play.last.war.balanceserver.BalanceServerApplication` | 8085 | 70001 |
| robot-client | `com.gzc.just.play.last.war.robotclient.RobotClientApplication` | 0（关闭） | — |
| all-in-one | `com.gzc.just.play.last.war.allinone.AllInOneApplication` | 8088 | 见下 |

> HTTP 端口仅作 Spring Boot 运维端口，游戏通信走 Netty TCP 端口。
> all-in-one 内端口与独立部署**不同**：scene 51001、gate 40001、login 30001、central 6001、balance 7001。

### 4. 启动机器人客户端

robot-client 会模拟 Unity 客户端走完整链路：
登录(40961) → Balance 取服(32770) → 连 Gate(8193) → 补全信息(8195) → 组队(8280) → 匹配(8284) →
进入战斗(16386) → 选英雄(16505/16506) → 加载完成(16520) → 移动(16409) / 技能(16395)。

## 配置说明

配置文件为各模块 `src/main/resources/application.yml`（**不是** `.properties`）。

### 公共：Nacos

```yaml
spring:
  cloud:
    nacos:
      discovery:
        enabled: true
        server-addr: ${NACOS_SERVER_ADDR:127.0.0.1:8848}
        namespace: ${NACOS_NAMESPACE:lastwar}
        group: ${NACOS_GROUP:DEFAULT_GROUP}
        register-enabled: ${NACOS_REGISTER_ENABLED:true}
        # 注册到 Nacos 的端口 = 各自的 Netty TCP 端口
```

### LoginServer（`login-server/src/main/resources/application.yml`）

```yaml
server:
  port: 8080
login:
  server:
    port: 30001        # Netty 端口（GateServer 连接）
    boss-threads: 1
    worker-threads: 4
    idle-time: 300
    id: 1
    password: login_password
sdk:                   # SDK 连接配置
  server:
    host: 127.0.0.1
    port: 9001
session:
  timeout: 1800
  cleanup:
    interval: 60
auth:
  token:
    expire: 3600
    secret: last_war_token_secret
  max:
    retry: 5
  lock:
    time: 300
```

### GateServer（`gate-server/src/main/resources/application.yml`）

```yaml
server:
  port: 8082
gate:
  server:
    port: 40001        # Netty 端口（客户端连接）
    boss-threads: 1
    worker-threads: 4
    idle-time: 300
    id: 1
    password: test_password
  token:
    ttl-seconds: 120
```

### SceneServer（`scene-server/src/main/resources/application.yml`）

```yaml
server:
  port: 8083
  servlet:
    context-path: /scene-server
lastwar:
  server:
    max-players: 1000
    tick-interval: 50     # 主循环间隔(ms)
  battle:
    max-duration: 1800    # 最大战斗时长(秒)
    tick-interval: 50     # 战斗 tick 间隔(ms)，20Hz
    max-participants: 20
  npc:
    respawn-time: 300
    update-interval: 100
    max-instances: 500
```

### all-in-one（`all-in-one/src/main/resources/application-dev-all-in-one.yml`）

以 SQLite + Caffeine 替代 MySQL + Redis：

```yaml
spring:
  datasource:
    driver-class-name: org.sqlite.JDBC
    url: jdbc:sqlite:./data/lastwar_dev.db
    hikari:
      connection-timeout: 30000
      maximum-pool-size: 10
  jpa:
    database-platform: org.hibernate.community.dialect.SQLiteDialect
    hibernate:
      ddl-auto: update
    properties:
      hibernate:
        connection.journal_mode: WAL
  cache:
    type: caffeine
    caffeine:
      spec: maximumSize=10000,expireAfterWrite=300s,expireAfterAccess=180s
```

## 架构概览

```
robot-client / Unity ──TCP 40001──▶ gate-server
                                      │ Nacos 服务发现
                                      ├──▶ login-server    (认证 / 令牌)
                                      ├──▶ central-server  (持久化 / 排行榜 / 匹配)
                                      └──▶ scene-server    (战斗核心)
```

- SceneServer 通过 `GSToSS.AskRegiste`(gsid + password) 主动连 GateServer 建立回推路由。
- BalanceServer 订阅 Nacos 上各服务的实例，只保留 `tcpReady=true` 的实例作为可用列表来源。
- 服务注册时序：TCP bind **成功后**才注册 Nacos，并携带元数据 `tcpReady=true`，连接方只连已就绪实例。

### 协议与编解码

- 协议定义在 `common/src/main/proto/*.proto`（proto2，26 个），生成的类位于
  `com.gzc.just.play.last.war.protobuf.<对端>.<类>`（如 `GCToSS`、`GSToGC`）。**消息 ID 即 proto 枚举值**。
- 客户端↔服务器：小端 4 字节长度前缀，帧体为 `[int32LE msgId][protobuf payload]`，发送用 `NetUtils.sendByteMsg`。
- 服务器↔服务器：`ServerMessage(msgId, payload)` 对象编解码，发送用 `NetUtils.sendServerMessage`。
  两种线格式不可混用。

### 线程模型

Netty 的 boss/worker 只负责拆帧；每条连接在 `ServerSession` 中由一条**虚拟线程**承载，
循环消费消息队列，业务逻辑在该虚拟线程上串行执行。战斗侧每场战斗一个 actor 虚拟线程，
`TICK_INTERVAL_MS=50`（20Hz），写操作经 `BattleThreadGateHelper` 入队。

### 消息分发

采用注解 + 注册表，无 `switch`：实现 `SimpleMessageHandler` 并标注
`@MessageHandler(name=..., serverTypes={...})`，由 `MessageHandlerScanner` 扫描进
`MessageHandlerManager` 的 `Map<Integer, SimpleMessageHandler>`；反序列化由
`@MessageDeserializer` + `*DeserializerConfig` 声明。启动时缺失反序列化器会打印 `[CONFIG ERROR]`。

## 功能说明

### LoginServer
用户注册/登录/登出、令牌生成与校验、密码重置、会话管理、登录失败锁定、心跳检测。

### GateServer
客户端连接管理、消息路由与转发、会话管理、心跳检测；经 Nacos 连接 LoginServer / SceneServer / CentralServer。

### SceneServer
战斗逻辑（`battle/system/` 下的 tick 系统）、游戏对象管理、技能系统、Buff 系统、野怪刷新、
AOI 视野（`sight/`）、广播（`network/broadcast/MessageBroadcaster`）。

### CentralServer
用户/角色/公会/背包/任务/成就/排行榜/匹配的持久化与查询，以及战斗结算（`FinishBattleHandler`）。

### BalanceServer
维护服务器列表与负载状态，向客户端下发可用服务器，健康检查与负载均衡（round-robin）。

### RobotClient
模拟客户端连接与游戏操作（移动、技能、攻击），状态机位于
`robotclient/statemachine/RobotStateMachine.java`，可用于压测与联调。

## 测试

### 单元测试

```bash
mvn test                                          # 全量
mvn test -pl scene-server                         # 单模块
mvn test -pl scene-server -Dtest=PositionTest     # 单个测试类
mvn test -pl scene-server -Dtest=PositionTest#someMethod
```

当前测试分布：`scene-server` 163 个、`central-server` 9 个、`common` 3 个；
`gate-server` / `login-server` / `balance-server` / `robot-client` 暂无单元测试。

注意：
- `all-in-one` 的 surefire 硬编码 `<skipTests>true</skipTests>`，不执行测试。
- `scene-server/src/test` 下的 `*Benchmark.java` 为 JMH 基准测试，命名不匹配 surefire 默认
  include 模式，不会被 `mvn test` 执行。
- Windows + JDK 21 下 `scene-server` 依赖 surefire 的 `argLine`
  （`-Djdk.net.URLClassPath.disableClassPathURLCheck=true`）与 `LOG_PATH` 系统属性，不要覆盖。

### 集成测试

`integration-test` 模块目前**没有任何测试代码**，只有 pom；`scripts/cmd/run-integration-tests.bat`
（执行 `mvn test -pl integration-test`）当前无测试可跑。端到端验证请使用 `robot-client` 或 `all-in-one`。

## 已知问题

- `scripts/cmd/start-login-server-simple.bat` 已失效：硬编码了不存在的路径 `e:/learn/projects/...`，
  且引用的 `com.lastwar.loginserver.SimpleLoginServerApplication` 类不存在。请使用 `start-login-server.bat`。
- `scripts/shell/start-all.sh`、`scripts/docker/Dockerfile`、`docker-compose.yml` 引用
  `gate-server-1.0.0.jar` / `scene-server-1.0.0.jar`，但这两个模块的可执行 jar 是 `*-1.0.0-exec.jar`
  （spring-boot-maven-plugin 配置了 `<classifier>exec</classifier>`），脚本需相应修正。
- `scene-server/pom.xml` 中 exec-maven-plugin 的 `mainClass` 仍为旧包名
  `...last.war.scene.server.SceneServerApplication`，`mvn exec:java` 会失败。

## 相关文档

- `docs/nacos/NACOS_INTEGRATION.md` — 启动时序与服务发现（最权威）
- `docs/network/` — 网络协议、连接架构、战斗与机器人链路分析
- `docs/thread/VIRTUAL_THREAD_*.md` — 虚拟线程模型
- `docs/cppToJava/battle/SceneServerAnalysis/` — C++ → Java 移植资料
- `docs/all-in-one/`、`docs/cacheAndDB/ER_Diagram.md`
- `openspec/architecture-principles.md` — 设计原则与评审依据（SOLID 七原则 + 项目级约束 A1-A9）；
  已在 `openspec/config.yaml` 的 context/rules、`change-review` 的 architecture-principles 维度、
  `.codebuddy/agents/architecture-reviewer.md` 三处强制执行；`openspec/specs/` 为各特性规格
- `CODEBUDDY.md` — 供 AI 编码助手使用的项目指引
