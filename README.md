# Last War Java Server

C++ 老服（`cpp_lastwar`，同机只读参考）的 Java 移植目标：一个**不含 Spring Boot** 的游戏服务器工程，
由手写 `main()` 完成启动、XML 提供配置、编译期 Dagger 图承担装配、服务发现走原生 Nacos SDK。

## 技术栈

| 项 | 版本 / 说明 |
| --- | --- |
| JDK | 25（大量使用虚拟线程；`pom.xml` 固定 `maven.compiler.release=25`，用 `--release` 严格校验 API 面） |
| Netty | 4.1.115.Final（服务器间通信均为 Netty TCP + protobuf） |
| DI | Dagger 2.51.1（编译期 DI 图）+ `javax.inject` |
| protobuf | 3.6.1（proto2，26 个 `.proto`） |
| 服务发现 | Nacos 2.5.5，**原生 `NamingService`**（Nacos-only，无静态 host/port 兜底） |
| 构建 | Maven 3.10.3（Maven Wrapper `./mvnw` / `mvnw.cmd` 锁定版本；无 `.mvn/maven.config`） |
| 启动参数 | Picocli 4.7.7（`info.picocli:picocli`，`@Command` / `@Option`） |
| 数据 / 缓存 | ALL_IN_ONE：SQLite + Caffeine；CLUSTER：MySQL（原生 JDBC）+ Redis（Jedis） |

> 去 Spring Boot 目标态已落地（change `remove-spring-boot`、`wire-runtime-assembly` 已归档）：
> 不启用 Servlet / Tomcat、不开放 HTTP 端口、不使用 `application*.yml` / `application*.properties`、
> 不新增 Spring 容器注解或容器生命周期回调。

## 模块结构

| 模块 | 说明 |
| --- | --- |
| **common** | proto 协议定义、Netty 编解码、消息分发框架、虚拟线程网络基类、XML 配置读取（`ServerConfigXml`）、原生 Nacos 注册/发现 |
| **login-server** | 登录服务器，认证与令牌 |
| **gate-server** | 网关服务器，客户端唯一入口，连接管理与消息路由 |
| **scene-server** | 场景/战斗服务器，战斗核心（最大模块） |
| **central-server** | 中心服务器，持久化、排行榜、匹配、战斗结算、battleId 单点发号 |
| **balance-server** | 负载均衡服务器，向客户端下发可用服务器列表（数据源只有 Nacos） |
| **robot-client** | 机器人客户端，模拟 Unity 客户端完整消息链路 |
| **all-in-one** | 单进程起全部服务（开发调试首选），由 `ServerDependencyGraph` / `ServerStateManager` / `ServerHealthChecker` 编排 |

模块固定 **8 个**，无 profile 增减。历史文档里出现的 `test-client` 不存在（实际为 `robot-client`），
`integration-test` 空壳模块已删除。

## 环境要求

1. **JDK 25**。默认 `JAVA_HOME` 指向 Java 11 会编译失败，先切换：

   ```bash
   # Windows (Git Bash)
   export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"
   ```

2. **Nacos 服务运行中**。服务器寻址全部通过原生 `NamingService` 完成，关掉 Nacos 或直接启动会
   抛 `IllegalStateException`（无静态兜底）。默认地址 `127.0.0.1:8848`、命名空间 `lastwar`，
   可用 `NACOS_SERVER_ADDR` / `NACOS_NAMESPACE` / `NACOS_REGISTER_ENABLED` 环境变量覆盖。
   约定时序：TCP bind **成功后**才注册，携带元数据 `tcpReady=true`；连接方只连 `tcpReady=true` 的实例。

## 快速开始

### 编译

```bash
./mvnw clean install -DskipTests                       # 全量构建安装（输出 mvn_build_all_install.log）
./mvnw -pl scene-server -am clean compile -DskipTests  # 单模块（含依赖）
```

Maven 版本由仓库根目录的 `mvnw`（Linux / macOS）与 `mvnw.cmd`（Windows）统一锁定为 3.10.3，
首次运行会把发行包下载到 `~/.m2/wrapper/dists`；Windows 下把 `./mvnw` 换成 `mvnw.cmd` 即可，
也可用 `python scripts/lastwar.py build` 走统一运维入口；项目规则门禁 `scripts/ci/check_all.py` 同样优先调用 wrapper。

等价的统一入口命令见下方「统一运维入口」（`python scripts/lastwar.py build`）；
单模块编译用 `python scripts/lastwar.py build --module scene-server`。

> `-DskipTests` 会激活 root pom 的 `skip-tests-fully` profile，连带 `maven.test.skip=true`，
> **连测试代码都不编译**；要跑测试就不要带这个参数。

### 启动（推荐：all-in-one）

```bash
java -jar all-in-one/target/all-in-one-1.0.0-exec.jar --mode=ALL_IN_ONE
```

`--mode` 显式选择部署形态（由 Picocli 解析，也读 `ServerConfig.xml` 的 `<DeploymentMode>`）；
另支持 `--mode ALL_IN_ONE` 空格形式、`-m` 短选项，以及 `--help` / `--version` 自描述。
`ALL_IN_ONE` 用 SQLite（`jdbc:sqlite:./data/dev.db`，WAL）+ Caffeine；
`CLUSTER` 用 MySQL + Redis，无静默降级。各服监听端口与独立部署共用同一套 `Xxx.server.port` 键。

### 启动（独立部署）

可执行 fat jar 由 maven-shade-plugin 生成，产物名为 `<模块>-1.0.0-exec.jar`（classifier=exec）：

```bash
java -jar login-server/target/login-server-1.0.0-exec.jar --mode=ALL_IN_ONE
java -jar gate-server/target/gate-server-1.0.0-exec.jar --mode=ALL_IN_ONE
java -jar scene-server/target/scene-server-1.0.0-exec.jar --mode=ALL_IN_ONE
java -jar central-server/target/central-server-1.0.0-exec.jar --mode=ALL_IN_ONE
java -jar balance-server/target/balance-server-1.0.0-exec.jar --mode=ALL_IN_ONE
```

单服务 / 集群的启动、停止、状态查询统一走 `python scripts/lastwar.py`（Win / Linux / macOS 同一套）；
容器见 `scripts/docker/Dockerfile` 与 `scripts/docker/docker-compose.yml`。

各模块主类与端口：

| 模块 | 主类 | Netty TCP |
| --- | --- | --- |
| login-server | `com.gzc.just.play.last.war.loginserver.LoginServerApplication` | 31001 |
| gate-server | `com.gzc.just.play.last.war.gateserver.GateServerApplication` | 40001 |
| scene-server | `com.gzc.just.play.last.war.sceneserver.SceneServerApplication` | 50001 |
| central-server | `com.gzc.just.play.last.war.centralserver.CentralServerApplication` | 60001 |
| balance-server | `com.gzc.just.play.last.war.balanceserver.BalanceServerApplication` | 7001 |
| robot-client | `com.gzc.just.play.last.war.robotclient.RobotClientApplication` | — |
| all-in-one | `com.gzc.just.play.last.war.allinone.AllInOneApplication` | 见上 |

> 端口来自 `common/src/main/resources/ServerConfig.xml` 的 `Xxx.server.port` 键，
> `ServerType.getPort()` 是其镜像（由 `AllInOneMultiServerWiringTest` 锁定一致）。
> 历史文档里的 51001 / 6001 / 8081–8085 等数字已废弃；Docker 部署脚本的宿主映射端口
> 另见 `scripts/docker/`，与进程实际监听端口不是同一口径。

## 统一运维入口

全部运维动作收敛到单一跨平台脚本 `scripts/lastwar.py`（Python 3，无第三方依赖）。
仓库已删除所有 `.bat` / `.ps1` / `.sh` 与 `scripts/python/` 下的历史一次性脚本；
唯一的例外是 Maven Wrapper 官方启动器 `mvnw` / `mvnw.cmd`，它是 IDE / CI 按文件名识别的
构建入口而非运维脚本，无法用 Python 替代该约定，用于锁定 Maven 3.10.3（见「编译」）。

```bash
python scripts/lastwar.py --help            # 列出全部子命令
python scripts/lastwar.py build            # mvn clean install -DskipTests
python scripts/lastwar.py clean --dry-run  # 预览 target 清理，不实际删除
python scripts/lastwar.py clean-db --dry-run    # SQLite 库与 -wal/-shm（两种文件名口径）
python scripts/lastwar.py clean-logs --dry-run  # 日志目录
python scripts/lastwar.py run              # 前台运行 all-in-one 单进程
python scripts/lastwar.py run-cluster      # 后台启动 5 个独立服务并写 pid
python scripts/lastwar.py status          # pid + 端口状态
python scripts/lastwar.py stop            # 按 pid 文件精确停止
python scripts/lastwar.py test --module scene-server
python scripts/lastwar.py check           # scripts/ci/check_all.py 全套门禁
python scripts/lastwar.py doctor          # JDK / Maven / 端口 / 产物自检
```

完整子命令集：build / clean / clean-db / clean-logs / run / run-cluster / start / stop /
restart / status / logs / test / check / format / docker / doctor / env-check / bench /
version / help。清理类命令带 `--dry-run`（只列清单不删文件）；`stop` 只按 pid 文件逐进程
停止，SHALL NOT 批量 pkill / 按进程名终止，以免误杀同机 Nacos。`build` / `test` 等需要
JDK 25 的命令会显式校验并给出修正提示，SHALL NOT 静默沿用默认的 JDK 11。

### 机器人客户端

`robot-client` 走完整链路：登录(40961) → Balance 取服(32770) → 连 Gate(8193) → 补全(8195) →
组队(8280) → 匹配(8284) → 进战斗(16386) → 选英雄(16505/16506) → 加载完成(16520) →
移动(16409) / 技能(16395)。

## 配置说明

配置主体是 **XML**（复制自 C++ `conf/` 的服务器级 XML + 各模块 `ServerConfig.xml`），
由 `common/config/CfgXml` 的 JDK DOM 解析器按 UTF-8 读取：

- `common/src/main/resources/ServerConfig.xml` — 全局键（端口、Nacos、战斗参数、robot 配置等）。
- all-in-one 的部署形态由 `--mode` 或 `<DeploymentMode>` 显式选择，SHALL NOT 静默降级。

关键键示例：

```xml
<login.server.port>31001</login.server.port>
<gate.server.port>40001</gate.server.port>
<scene.server.port>50001</scene.server.port>
<central.server.port>60001</central.server.port>
<balance.server.port>7001</balance.server.port>
<lastwar.netty.auto-start>true</lastwar.netty.auto-start>
```

> 标签名沿用历史 Spring 配置键名，但读取方是 XML 解析器，与 Spring Boot 无关；
> SHALL NOT 新增 `application*.yml`、`@Value`、`@ConfigurationProperties` 等 Spring 配置入口。

## 架构概览

```
robot-client / Unity ──TCP 40001──▶ gate-server
                                      │ Nacos 服务发现
                                      ├──▶ login-server    (认证 / 令牌)
                                      ├──▶ central-server  (持久化 / 排行榜 / 匹配)
                                      └──▶ scene-server    (战斗核心)
```

- 反向链路：scene-server 通过 `GSToSS.AskRegiste`(gsid + password) 主动连 gate-server 建立回推路由。
- balance-server 的服务器列表数据源只有 Nacos。
- 服务注册：TCP bind 成功后注册，元数据 `tcpReady=true`，连接方只连已就绪实例。

### 协议与线格式

- 协议在 `common/src/main/proto/*.proto`（proto2，26 个），生成类位于
  `com.gzc.just.play.last.war.protobuf.<对端>.<类>`；**消息 ID 即 proto 枚举值**。
- 客户端↔服务器：`NetUtils.addNettyCodec()` = 小端 4 字节长度前缀，帧体 `[int32LE msgId][protobuf payload]`，
  发送用 `NetUtils.sendByteMsg`。
- 服务器↔服务器：`ServerMessage(msgId, payload)` 对象编解码，发送用 `sendServerMessage`。
  两种线格式不可混用。

### 线程模型

boss/worker 只拆帧；`ServerSession` 构造时由 `Thread.ofVirtual()` 起一条每连接虚拟线程，
循环 poll `ConcurrentLinkedQueue`，业务在该虚拟线程串行执行。战斗侧每场战斗一个
`BattleActorRuntime`（单虚拟线程 actor + `BattleInbox`），`TICK_INTERVAL_MS=50`（20Hz），
写操作经 `BattleThreadGateHelper` 入队。异步统一走 `VirtualExecutors`（线程名 `vt-<业务名>-N`）。

### 消息分发

注解 + 注册表，无 `switch`：实现 `SimpleMessageHandler` 并标 `@MessageHandler(name=..., serverTypes={...})`，
`MessageHandlerScanner` 按 serverType 扫入 `MessageHandlerManager`；反序列化由
`@MessageDeserializer` + `*DeserializerConfig` 声明，启动时缺失会打印 `[CONFIG ERROR]`。
心跳是应用层的（`8193 → 24577`），`IdleStateHandler` 在源码里被注释掉了。

## 测试与质量门禁

```bash
./mvnw test                                        # 全量
./mvnw test -pl scene-server                       # 单模块
./mvnw test -pl scene-server -Dtest=GameObjectTest   # 单个测试类
./mvnw test -pl scene-server -Dtest=GameObjectTest#someMethod
```

测试分布（用例数，实测）：`scene-server` 1147、`central-server` 174、`common` 117、
`gate-server` 18、`login-server` 15、`balance-server` 13、`robot-client` 18、`all-in-one` 16，
合计 1518。

- `all-in-one/pom.xml` 的 surefire 硬编码 `<skipTests>true</skipTests>`，`-DskipTests=false` 无法覆盖。
- `scene-server` 自建 surefire（3.2.5），`argLine=-Djdk.net.URLClassPath.disableClassPathURLCheck=true`
  + `LOG_PATH` 是 Windows + JDK 25 的必要兜底，不要覆盖；它还把 `../common/target/classes` 与
  `../common/target/generated-sources/protobuf/java` 追加到 classpath。
- `scene-server/src/test` 下的 `*Benchmark.java` 是 JMH，命名不匹配 surefire 默认 include，不会执行。
- 全库静态门禁：`python scripts/ci/check_all.py`（8 步：编码 / 中文注释·英文日志双向扫描 /
  战斗内零并发保护 API / 热更形态 / 结构 diff / spotless / checkstyle / 契约测试），
  CI 由 `.github/workflows/ci.yml` 承载，本地同一命令即可复现。

## 已知问题

- 历史 OS 分裂脚本（`run-all-in-one.bat`、`scripts/cmd/start-*.bat`、`scripts/shell/*.sh` 等）
  已于 2026-11-25 全部删除，功能统一由 `python scripts/lastwar.py` 提供；
  其中失效的 Spring profile 参数与硬编码路径不再存在。
- `scene-server/pom.xml` 里 exec-maven-plugin 的 mainClass 仍是旧包名
  `...last.war.scene.server.SceneServerApplication`，`mvn exec:java` 会失败。
- balance-server 端口与 Docker 宿主映射已于 2026-11-25 统一为 7001（`ServerConfig.xml` 单一来源）；
  SQLite 库文件名统一为 `dev.db`。历史文档正文按只增不改留档，可能仍见旧值。
- 历史文档（`docs/cppToJava/phase*`、`MIGRATION_*` 报告、openspec 归档 change 等）记录的是当时形态，
  按只增不改留档；**生效口径以本文件、`CODEBUDDY.md` 与代码为准**。

## 相关文档

- `docs/topics/nacos/01-服务发现-Nacos集成.md` — 启动时序与服务发现
- `docs/topics/network/` — 网络协议、连接架构、战斗与机器人链路分析（18 篇）
- `docs/topics/thread/` — 虚拟线程模型与 battle 线程归属审计（13 篇）
- `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md` — 按服务器分类的 C++→Java 知识库总索引
- `docs/cppToJava/servers/scene/00-索引.md` — 场景服（`ss`）知识库单一导航入口
- `docs/cppToJava/servers/scene/` — 场景服移植一手资料（82 篇事实来源，2026-12-08 已物理归位；`MIGRATION.md` 为迁移提示页）
- `docs/topics/cacheAndDB/02-缓存-ER图.md` — 数据模型 ER 图（`docs/all-in-one/` 早期文档已按批 2 消化删除）
- `openspec/architecture-principles.md` — 设计原则与评审依据（SOLID 七原则 + 约束 A1–A10），
  在 `openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、
  `.codebuddy/agents/architecture-reviewer.md` 三处强制执行
- `CODEBUDDY.md` — 供 AI 编码助手使用的项目指引（含 JDK 25、只读外部源码、Git 边界等约定）
