# CODEBUDDY.md

This file provides guidance to CodeBuddy Code when working with code in this repository.

Last War 游戏服务器（Java 25 + Netty 4.1.115 + Dagger 编译期 DI 图 + 原生 JDBC，多模块 Maven，根包 `com.gzc.just.play.last.war`）。

> **去 Spring Boot 目标态（change `remove-spring-boot` 已归档，6 批完成；后续
> `wire-runtime-assembly` 已归档，6 子批完成）**：本工程不以 Spring Boot 为启动壳。
> 启动配置来自 XML（复制自 C++ `conf/` 的服务器级 XML + 各模块 `ServerConfig.xml`），
> 由 `common/config/CfgXml` 读取；进程级 / 会话级装配由编译期 Dagger 图承担；每个模块由手写
> `main()` 完成「读配置 → 显式装配 → 启动 → 关闭」全链路，容器生命周期回调已全库清零，
> 可执行产物为 `xxx-1.0.0-exec.jar`（maven-shade-plugin）。服务发现仍走原生 `NamingService`
> （Nacos-only，见下）。规则先行、代码分批对齐完成，详见
> `openspec/changes/archive/2026-11-22-remove-spring-boot/` 与
> `openspec/changes/archive/2026-11-24-wire-runtime-assembly/`。
> 新增 / 修改代码 SHALL 按目标态编写，不得新增 Spring 容器注解或 `application*.yml`。

## 环境前提：必须先切 JDK 25

`pom.xml` 固定 `maven.compiler.release=25`（`maven-compiler-plugin` 用 `--release` 严格校验 JDK API 面，产物仍为 class file 69），且代码大量使用虚拟线程（`Thread.ofVirtual()`）。
环境里 `PATH` 中的 `java` 可能仍是 **Java 11**（`D:\soft\green\jdk\konaJdk\11`），不显式前置 JDK 25 的 bin 会编译失败。

JDK 25 在 `D:\soft\green\jdk\konaJdk\25`。Bash 下每个命令前置覆盖（不污染全局）：

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH" && java -version
```

## 铁律：外部源码目录只读（C++ 服务器 + Unity 客户端）

本工程是把同机器上 VS2010 的 C++ 老服务器（已下线终结、**不受 Git 管理**）逐模块移植为 Java。
C++ 与 Java 是**同级目录**，共同父目录为 `C:\lastWar\Server_2015021`：

```
C:\lastWar\Server_2015021\
├── cpp_lastwar\     ← C++ 服务器源码（只读参考）
├── unity_lastwar\   ← Unity 客户端源码（只读参考）
└── java_last-war\    ← Java 工程（唯一 Git 仓库、唯一可写目录）
```

- **只读（外部源码）**：对 `cpp_lastwar` 与 `unity_lastwar` 只允许 Read / Grep / Glob。
  **禁止** Write / Edit / MultiEdit / 批量替换 / 格式化，**也不得用 Bash 或任何其它间接方式写入**。
  两者都**不受本 Java 项目的 Git 管理**，误写无法回滚，而它们是唯一的原件。
  （即便这些目录自身偶然存在 `.git`，也不构成任何可回滚保障——一律按只读对待。）
- **只写 Java**：所有产出落在 `java_last-war` 内；C++ 与 Unity 仅作语义参考。
- 分析 Unity 客户端用于**交叉验证**服务端语义：客户端怎么解析/表现，反推服务端该发什么。
  协议契约的真相是 C++ 侧 `ThirdFunc/ProtoFile/*.proto`，C# 的 `Assets/ProtobuMsg/` 是生成产物，不作准。
- 引用 C++ 代码一律用绝对路径（`C:/lastWar/Server_2015021/cpp_lastwar/...`）。
- C++ 源文件是 GBK + CRLF；Read 工具能正确解码中文注释，无需手动转码。
- 确需修改 C++ 或 Unity（例如补注释）必须先向用户确认。
- 移植范围：第一方代码约 560 个文件（`SceneServer` 260、`CentralServer` 116、`LoginServer` 37、
  `Share` 36、`GateServer` 30、`Robot` 39、`BalanceServer` 12、`ELogging` 18）。
  `CommonCPlus`(10105) 与 `ThirdFunc`(2314) 绝大多数是第三方库
  （boost / ice / mysql / protobuf / curl / openssl / tbb / libevent / lua / breakpad），**不是移植对象**，
  检索时排除，否则噪声极大。

检索 C++ 战斗逻辑优先用 skill 自带脚本（自动定位两个工程根，不依赖 `parents[N]` 的层级巧合）：

```bash
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py <关键字> --include-docs
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py --list-modules
```

脚本自动探测同级的 `cpp_lastwar` 与 `java_last-war`；也可用环境变量显式指定：
`LASTWAR_CPP_ROOT` / `LASTWAR_JAVA_ROOT`。

## 常用命令

仓库根目录有 Maven Wrapper `mvnw`（Linux / macOS）与 `mvnw.cmd`（Windows），
由 `.mvn/wrapper/maven-wrapper.properties` 锁定 Maven 3.10.3（wrapper 脚本 3.4.0）；无 `.mvn/maven.config`。
Windows 平台；CI 由 `.github/workflows/ci.yml` 承载（GitHub Actions，GitCode → GitHub 同步由用户配置）。
下文 `mvn` 示例一律可用 `./mvnw`（Windows 用 `mvnw.cmd`）替代，以统一 Maven 版本。

### 脚本选型（跨平台，长期执行）

项目在 **Windows 与 Linux** 两种开发机上都会开发。新增或修改脚本（CI、工具、构建辅助）
SHALL 优先用 **Python / Node.js** 这类跨平台实现；只有确实无法用它们实现时才退到
平台专用 shell（PowerShell / bash），并在注释里说明原因。CI workflow 的 `run` 步骤同样适用。

**统一运维入口**：`scripts/lastwar.py`（2026-11-25 起唯一入口），子命令覆盖
build / clean / clean-db / clean-logs / run / run-cluster / start / stop / restart /
status / logs / test / check / format / docker / doctor / env-check / bench / version / help；
全部 `.bat` / `.ps1` / `.sh` 与 `scripts/python/` 历史一次性脚本已删除；唯一例外是 Maven Wrapper
官方启动器 `mvnw` / `mvnw.cmd`（IDE / CI 按文件名识别的构建入口，非运维脚本，Python 无法替代该约定）。
`scripts/ci/check_all.py` 的 Maven 调用优先走 wrapper（Windows 为 `mvnw.cmd`，其它平台为 `mvnw`），
缺失时才回落 PATH 的 `mvn`。进程启动参数
由 Picocli 4.7.7（`info.picocli:picocli`，版本在 root pom 管理）解析：
`--mode=ALL_IN_ONE|CLUSTER`、`--help` / `--version`、`@Command` / `@Option` 声明式定义。

现有落点：`scripts/ci/check_all.py`（项目规则门禁总入口，共 11 步，详见 check_all.py）、
`check_encoding.py`、`check_language.py`、`check_thread_ownership_no_lock.py` 均为 Python；
原 `scripts/ci/check-all.sh` 已按本约定删除。本地执行 `python scripts/ci/check_all.py`
即可复现 CI 的全部检查。

Windows 侧写 Python 脚本的实测要点：用 `D:/...` 形式的绝对路径（Git Bash 的 `/d/...`
形式 Python 不识别）；`os.pathsep` 拼 `PATH`；`shutil.which()` 解析外部命令（`mvn` 在
Windows 下是 `mvn.CMD`，`subprocess` 列表形式可直接执行）；`sys.executable` 调用其它
Python 脚本（`mvnw.cmd` 同样可被列表形式直接执行）；外部命令一律用列表形式、不经过 shell，
避免 `-Dtest=*ContractTest` 这类参数被 glob 展开。

### 构建

```bash
# 全量构建安装（等价统一入口命令见下方「脚本选型」）
./mvnw clean install -DskipTests

# 单模块（含依赖模块）
./mvnw -pl scene-server -am clean compile -DskipTests

# 统一跨平台入口（Win / Linux / macOS 同一套，详见 README「统一运维入口」）
python scripts/lastwar.py --help
```

注意：`-DskipTests` 会激活 root pom 的 `skip-tests-fully` profile，它连带设置 `maven.test.skip=true`，
即**连测试代码都不编译**。想跑测试就不要带这个参数。

模块固定 8 个，无 profile 增减：`common, scene-server, gate-server, login-server, central-server, balance-server, robot-client, all-in-one`。
`integration-test` 空壳模块（只有 pom、无源文件）与其 `scripts/cmd/run-integration-tests.bat` 已于 2026-11-25 删除。

### 测试

Surefire 默认 include 模式（`Test*` / `*Test` / `*Tests` / `*TestCase`），无自定义 includes。全仓库**无 failsafe**。

```bash
./mvnw test                                        # 全量
./mvnw test -pl scene-server                       # 单模块
./mvnw test -pl scene-server -Dtest=GameObjectTest   # 单个测试类
./mvnw test -pl scene-server -Dtest=GameObjectTest#someMethod   # 单个方法
./mvnw test -pl common -Dtest=ByteOrderTest
```

- 测试分布（实测，用例数 / 测试类数）：`scene-server` 1147 / 210、`central-server` 174 / 41、
  `common` 117 / 26、`gate-server` 18 / 5、`login-server` 15 / 4、`balance-server` 13 / 4、
  `robot-client` 18 / 5、`all-in-one` 16 / 5；全量合计 1518 个用例（300 个测试类）。
- `all-in-one/pom.xml` 的 surefire 硬编码 `<skipTests>true</skipTests>`，`-DskipTests=false` 无法覆盖。
- `scene-server/pom.xml` 自建 surefire（3.2.5），`argLine=-Djdk.net.URLClassPath.disableClassPathURLCheck=true`
  + `systemPropertyVariables/LOG_PATH`，是 Windows+JDK25 的必要兜底——**不要覆盖 argLine**，否则 Windows 下报
  URLClassPath / Log4j2 `InvalidPathException`。它还把 `../common/target/classes` 和
  `../common/target/generated-sources/protobuf/java` 追加到 classpath。
- `scene-server/src/test` 下的 `*Benchmark.java` 是 JMH，命名不匹配默认 include，**不会被 surefire 执行**。
- 端到端验证请用 `robot-client` 或 `all-in-one`；无独立集成测试模块。

### Lint / 静态分析

**没有任何** spotbugs / PMD / enforcer。JaCoCo 0.8.16 在 `login-server` / `central-server` /
`balance-server` 中启用 `prepare-agent` / `report` 与 80% INSTRUCTION `check`（已支持 Java 25 /
class file 69）；三模块实测覆盖率 0.8278 / 0.8019 / 0.8132，`check` 绑定 `verify` 使日常
`install` 必经覆盖率门禁。规则文本与 0.80 阈值保留，SHALL NOT 静默降阈值。
格式与结构检查走 **Spotless + Checkstyle**（root pom 的 `pluginManagement`，配置见
`config/eclipse-java-formatter.xml` 与 `config/checkstyle.xml`）：
- `mvn spotless:check` 绑 `validate`，`ratchetFrom=origin/main` 只对变更文件生效（CI 需 `fetch-depth: 0`）。
- `mvn checkstyle:check` 已于 2026-11-18 收紧为**硬门禁**（`failOnViolation=true`、
  `violationSeverity=warning`，全库存量违规已清理至 0）。
- CI 由 `python scripts/ci/check_all.py` 统一跑这两步，本地执行同一命令即可复现。

### 启动

各模块启动类（手写 `main()`；启动 / 停止统一走 `python scripts/lastwar.py`，目标态不再有
`mvn spring-boot:run` 或 `scripts/cmd/start-*.bat`）：

| 模块 | 主类 | Netty TCP |
|---|---|---|
| login-server | `...loginserver.LoginServerApplication` | 31001 |
| gate-server | `...gateserver.GateServerApplication` | 40001 |
| scene-server | `...sceneserver.SceneServerApplication` | 50001 |
| central-server | `...centralserver.CentralServerApplication` | 60001 |
| balance-server | `...balanceserver.BalanceServerApplication` | 7001 |
| robot-client | `...robotclient.RobotClientApplication` | — |
| all-in-one | `...allinone.AllInOneApplication` | 见下 |

```bash
# 单进程起全部服务（开发调试首选）；--mode 显式选择部署形态，配置读 ServerConfig.xml
java -jar all-in-one/target/all-in-one-1.0.0.jar --mode=ALL_IN_ONE
```

## 架构

### 运行时拓扑

服务器之间**全部走 Netty TCP + protobuf 二进制**。各模块是无 Spring Boot 依赖的**普通 Java 进程**：不启用 Servlet / Tomcat、不开放 HTTP 端口；配置由 XML 提供、装配由编译期 Dagger 图提供、入口是手写 `main()`，Nacos 发现走原生 `NamingService`。

```
robot-client / Unity  ──TCP 40001──▶  gate-server
                                        │  Nacos 服务发现
                                        ├──▶ login-server    (认证/令牌)
                                        ├──▶ central-server  (持久化/排行榜/匹配)
                                        └──▶ scene-server    (战斗核心)
```

反向链路：scene-server 通过 `GSToSS.AskRegiste`(gsid+password) 主动连 gate-server 建立回推路由
（`gate-server/.../connection/GateServerConnector.java`）。
`balance-server` 向客户端下发服务器列表，数据源只有 Nacos。

`all-in-one` 各服监听端口与独立部署共用 `common/src/main/resources/ServerConfig.xml` 的
`Xxx.server.port` 键（login 31001 / gate 40001 / scene 50001 / central 60001 / balance 7001，五值两两互异）；
`ServerType.getPort()` 是该键集合的镜像，由 `AllInOneMultiServerWiringTest` 锁定一致，供健康巡检 TCP 连接
与启动日志使用。历史文档里的 51001 / 6001 等数字已废弃，Docker 部署脚本另做宿主→容器端口映射。

### Nacos 是强制的

`common/.../connection/NacosAwareConnector.java` 和 `VirtualThreadNettyServer.registerToNacos()`
在 `spring.cloud.nacos.discovery.enabled=false` 时直接抛 `IllegalStateException`——**已无静态 host/port 兜底**，
关掉 Nacos 或直接启动会失败。约定时序：TCP bind **成功后**才注册，并携带元数据 `tcpReady=true`；
连接方只连 `tcpReady=true` 的实例。默认 `127.0.0.1:8848`，namespace `lastwar`，
可用 `NACOS_SERVER_ADDR` / `NACOS_NAMESPACE` / `NACOS_REGISTER_ENABLED` 环境变量覆盖。

### common 模块：协议与网络骨架

- **协议**：`common/src/main/proto/*.proto`（26 个，proto2），由 protobuf-maven-plugin 生成到
  `com.gzc.just.play.last.war.protobuf.<对端>.<类>`（如 `GCToSS`、`GSToGC`）。**消息 ID 就是 proto 枚举值**，
  如 `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE = 16386`。
- **两种线格式，别混用**：
  - 客户端↔服务器：`NetUtils.addNettyCodec()` = `LengthFieldBasedFrameDecoder` + `LengthFieldPrepender`（**小端 LE**，4 字节长度），
    帧体为 `[int32LE msgId][protobuf payload]`。发消息用 `NetUtils.sendByteMsg`。
  - 服务器↔服务器：`connection/ServerToServerMessageEncoder/Decoder`，包装成 `ServerMessage(msgId, payload)` 对象。用 `sendServerMessage`。
- **线程模型（两级）**：boss/worker 只做拆帧；`ServerSession` 构造时 `Thread.ofVirtual()` 起一条**每连接一个的虚拟线程**，
  循环 poll `ConcurrentLinkedQueue`（空闲 `Thread.sleep(1)`）。业务逻辑在该虚拟线程上串行执行，天然单线程。
- **消息分发是注解+注册表，没有 switch**：实现 `SimpleMessageHandler` 并标
  `@MessageHandler(name=..., serverTypes={...})`（`common/.../annotation/MessageHandler.java`）；
  `MessageHandlerScanner` 按 serverType 扫描进 `MessageHandlerManager` 的 `ConcurrentHashMap<Integer, SimpleMessageHandler>`。
  反序列化同理：`@MessageDeserializer` + `*DeserializerConfig` 类（见 `robot-client/.../config/RobotClientDeserializerConfig.java`）。
  启动时会 `checkMissingDeserializers()` 并打印 `[CONFIG ERROR]`——见到就补反序列化器。
- **心跳是应用层的**：`IdleStateHandler` 在源码里被注释掉了（`VirtualThreadNettyServer.java` 约 261 行），
  靠 `common/.../heartbeat/ServerHeartbeatRequestHandler.java`（8193→24577）+ 虚拟线程定时任务。别指望 Netty 空闲检测。

### scene-server：战斗核心（最大的模块，302 个源文件，占全库一半以上）

入口 `SceneNettyServer`，handler 在 `sceneserver/handler/*Handler.java`。

- 状态中心：`battle/manager/BattleSession.java`（子类 `GuideBattleSession`）。
- 每场战斗一个 `BattleActorRuntime`：**单虚拟线程 actor** + `BattleInbox` 队列，`TICK_INTERVAL_MS=50`（20Hz），
  `MAX_MESSAGES_PER_TICK=256`。所有写操作经 `BattleThreadGateHelper` 入队。
- Tick 阶段（`processUnitTick` / `processPassiveTick` / `processEffectTick` / `processSpawnTick` / `processSightTick` / `processRobotAiTick`）
  分发到 `battle/system/`：`BattleUnitTickSystem`、`BattleSpawnSystem`（野怪刷新）、`BattleEffectTickSystem`、
  `BattlePassiveTickSystem`、`SightSystem`、`MovementSyncSystem`、`SkillStateSyncSystem`。
- 配套：`battle/effect/BattleEffectManager`、`battle/combat/BattleCombatAppService`、`battle/heartbeat/BattleHeartbeatManager`、
  `skill/`(7)、`buff/`(5)、`damage/`(4)、`passive/`；广播 `network/broadcast/MessageBroadcaster`；
  AOI 在 `sight/`；Gate 路由 `gs/GateServerManager` + `battle/manager/UserNetRegistry`（gsid+nsid→guid）。
- 配置由 `config/*ConfigManager` 读 `scene-server/src/main/resources/map/*.xml`、`guide/*.xml`。

### robot-client

`NettyRobotClient` 用 Bootstrap 连 Gate，复用 `VirtualThreadServerFramework(ServerType.ROBOT_CLIENT)`；
状态机 `statemachine/RobotStateMachine.java`。走完整链路的固定消息 ID 序列：
LS 登录 40961 → BS 32770 → GS 8193 → 补全 8195 → 组队 8280 → 匹配 8284 → SS 进战斗 16386 →
选英雄 16505/16506 → 加载完成 16520 → 移动 16409 / 技能 16395。
`RobotClientManager` 用虚拟线程池批量起机器人（心跳巡检 30s、统计 60s、Nacos 地址刷新 30s）。

### all-in-one

`AllInOneApplication` 由手写 `main()` 显式读 XML → 构造显式工厂 → 构建 Dagger 图 → 启动各服务 → 注册 shutdown hook；各模块实例由图根组件与 `ServerDependencyGraph` 编排，不再有 `AllInOneImportConfiguration` 的 `@Import` 清单。
部署形态由 `--mode` 或 `ServerConfig.xml` 的 `<DeploymentMode>` 显式选择：ALL_IN_ONE 用 SQLite（`jdbc:sqlite:./data/dev.db`，WAL）+ Caffeine，CLUSTER 用 MySQL + Redis（集群实现登记后续 change，当前显式报错不静默降级）。Nacos 仍由 TCP bind 成功后手动注册。
编排逻辑在 `allinone/orchestration/{ServerDependencyGraph,ServerStateManager,ServerHealthChecker}.java`。
（8.2c-8b-web-remove 已删除未接线的 `orchestration-dashboard.html` 与 HTTP 运维层。）

## 已知陷阱

1. **README.md 已于 2026-11-25 按目标态重写**，可作为启动 / 配置 / 端口 / 模块的生效口径；
   `docs/` 下的历史指南（尤其 `docs/cppToJava/phase*`、`docs/all-in-one/` 早期文档）仍保留早期
   Spring Boot 形态的描述，已统一在文首追加「2026-11-25 现状说明」，按只增不改留档，
   SHALL NOT 照抄其中的 `application*.yml` / `spring-boot:run` / Spring 容器注解 / 8081–8085 端口。
   `test-client` 模块不存在（实际是 `robot-client`）；运维脚本只有 `scripts/lastwar.py` 一个入口，
   `scripts/cmd/` 与 `scripts/shell/` 已删除。
2. **同名类泛滥**，导错包是高频错误：**2026-10-31 已收敛**，权威实现清单见
   `.codebuddy/rules/Java代码格式规范.md` 的「同名类：权威实现清单」。要点：
   - 消息处理器**注解**是 `common.annotation.MessageHandler`；处理器基类是
     `common.handler.SimpleMessageHandler`。`common.message.MessageHandler` 泛型接口及其
     `VirtualThreadServerFramework` 注册重载已于 2026-11-18 按死代码删除（见 change
     `remove-unused-early-java-classes`）。
   - 反序列化：注解 `common.annotation.MessageDeserializer` + 接口 `common.serializer.MessageDeserializer`。
   - `common.message` 包（`MessageDeserializer` / `MessageSerializer` / `SerializerFactory` /
     `MessageDeserializerFactory` / `SimpleMessageHandler` / `MessageHandler`）**整包已删除**：
     2026-10-31 删零引用旧平行实现，2026-11-18 删最后的泛型处理器接口。
   - 坐标统一用 `sceneserver.gameobject.base.Position`（lombok 纯 DTO）+ `Vector3`；
     `common.model.Position`（带 `distanceTo`/`getDirection`）是早期 Java 自造、零生产调用，
     已于 2026-11-18 连同 `PositionTest` 一并删除。
   - 判定某个同名类是否能删，**只统计 import 引用会漏**：同包引用不要 import、跨模块同包引用也查不到，
     必须再查全限定名字符串与反射（见 openspec 归档 `2026-10-31-resolve-duplicate-class-names`）。
3. 可执行 fat jar 由 root pom 的 `maven-shade-plugin`（`shadedClassifierName=exec`）生成，
   产物为 `<模块>-1.0.0-exec.jar`；`scripts/docker/Dockerfile`、
   `scripts/docker/docker-compose.yml` 已同步为 `-exec.jar` + `--mode=ALL_IN_ONE` + 真实端口，
   且 Dockerfile 不再 COPY / CMD 引用已删除的 `.sh`。历史 OS 分裂脚本（含
   `run-all-in-one.bat` 的旧 Spring profile 参数与旧 jar 名）已于 2026-11-25 全部删除。
4. `scene-server/pom.xml` 里 exec-maven-plugin 的 mainClass 写成旧包名
   `...last.war.scene.server.SceneServerApplication`（实际是 `...sceneserver...`），`mvn exec:java` 会失败。
5. 真实端口来自 `common/src/main/resources/ServerConfig.xml` 的 `Xxx.server.port` 键，`ServerType.getPort()`
   是其镜像（由 `AllInOneMultiServerWiringTest` 锁定一致）；8001–8005 / 8081–8085 等历史端口口径已废弃。
6. `common` 用 protobuf-maven-plugin + os-maven-plugin extension + build-helper 加源码根；
   `scene-server` 额外把 `../common/target/generated-sources/protobuf/java` 加为源码根。
   改 proto 后要先 `mvn install -pl common` 才能被其它模块看到。

## 设计原则

`openspec/architecture-principles.md` 是本仓库的设计与评审依据（SOLID 七原则 + 项目级约束 A1-A10），
新增代码和重构必须逐条对照。它已在三处**强制执行**：`openspec/config.yaml` 的 `context`/`rules`
（注入 propose / apply 的产物生成）、`.codebuddy/workflows/change-review.js` 的
`architecture-principles` 评审维度、`.codebuddy/agents/architecture-reviewer.md`
（按检查表逐条核对的只读评审员）。原则层与细则分开：`.codebuddy/rules/` 是可执行细则
（冲突时以它为准），架构原则文档是评审判定依据。
`openspec/specs/` 现有 118 个 spec，`openspec/changes/archive/` 有 158 个带日期的归档变更记录；
活动 change 数随迭代变化，用 `openspec list` 查看。

## 值得读的文档

- `docs/topics/nacos/01-服务发现-Nacos集成.md` — 最权威的启动时序说明
- `docs/topics/network/` — 网络协议 / 连接架构 / 战斗与机器人链路等 18 篇，见 `docs/topics/00-索引.md`
- `docs/topics/thread/` — 虚拟线程模型与 battle 线程归属审计等 13 篇，见 `docs/topics/00-索引.md`
- `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md` — 按 C++ 服务器分类的知识库总索引（登录 / 负载服 / gate / 中央服 / 场景服 / 机器人 + 公共层），含 token→目录映射；涉及 C++ 语义的改动按 `.codebuddy/rules/移植文档沉淀规则.md` 落到对应服
- `docs/cppToJava/servers/scene/00-索引.md` — 场景服（`ss`）知识库的**单一导航入口**
- `docs/cppToJava/servers/scene/` — 场景服（`ss`）的 C++→Java 移植一手资料（含 `details/` 子目录），82 篇为**唯一事实来源**，2026-12-08 已物理归位，旧路径留 `MIGRATION.md` 提示页
- `docs/topics/cacheAndDB/02-缓存-ER图.md` — 数据模型 ER 图（`docs/all-in-one/` 早期文档已按批 2 消化删除）
