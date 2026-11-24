## 背景与实测（开工前）

归档 change `2026-11-22-remove-spring-boot` §15.6 把运行时装配接线留后续 change，本 change 承接。
开工前全库实测（2026-11-22）：

| 项 | 实测 | 现状 |
|---|---|---|
| 手写 `main()` | 7 个 | 全部止于 `DeploymentModeFactory.resolveMode` + `NamedShutdownHook` 打日志 |
| 图入口 | 6 个 `*ProcessGraphEntry.initializeGraph()` | 仍是 `@PostConstruct`，无容器触发 |
| 显式工厂方法 | 116 个 `*Configuration` 的 `public Xxx xxx()` | 只剩 `new Xxx()`，无人调用、字段无注入 |
| 生命周期注解 | 52 处 / 53 文件 | jakarta `@PostConstruct` / `@PreDestroy`，依赖已不存在的容器回调 |
| Netty server | 7 子类 + `VirtualThreadNettyServer` 基类 | 基类 8 个配置字段（bossThreads / workerThreads / idleTime / serverHost / nacosEnabled / nacosRegisterIp / nettyAutoStart / messageHandlerScanner）+ 2 个 `@Inject` 字段原靠 `@Value` / `@Autowired`，剥离后为默认 0/null |
| 配置类 | 28 个 `*Configuration.java` | 退化为显式工厂方法，无调用点 |
| all-in-one 编排 | `ServerDependencyGraph` / `ServerStateManager` / `ServerHealthChecker` | 数据结构与状态机在，无人驱动；`registerServerBean` 已备好 |
| 反序列化/处理器显式装配 | `ExplicitCollectionConfig` | 已提供 `explicitHandlerCollection` / `messageHandlerRegistry` / `messageHandlerScanner` / `messageDeserializerScanner` 完整显式链，可直接复用 |
| 打包 | 缺失 | `spring-boot-maven-plugin` 已删，未补 shade/assembly |
| CLUSTER | 显式失败 | `DeploymentModeFactory` 按决策 3 抛 `UnsupportedOperationException` |

`login-server` 纵向切片实测：`LoginServerConfiguration` 8 个工厂方法、`LoginGraphEntryConfiguration` 1 个带参工厂方法、
`LoginProcessGraphEntry` 需 `SDKConfig` / `ServiceDiscovery` / `AuthService` / `List<SimpleMessageHandler>` 四参；
5 个 handler 与 `SDKConnector` 共 6 个 `@Inject` 字段（包级可见）；`LoginNettyServer` 自持 private
`loginServerPort` / `loginServerHost`（原 `@Value`）；`SDKConfig.init()` / `AuthService.init()` /
`SDKConnector.init()` / `destroy()` / `LoginMessageHandler.shutdownBsAddrExecutor()` /
`LoginProcessGraphEntry.initializeGraph()` / `shutdownGraph()` 共 7 处生命周期注解。
既有 `LoginProcessGraphSmokeTest` 直接显式调用 `initializeGraph()` / `shutdownGraph()`，删注解不破坏它。

## 决策 1：change 组织与子批划分

本 change 承接 15.6 全范围，按用户裁定「拆子批、本轮只做一块」组织为 6 个子批，
change 保持活动直到全部子批完成才同步主 spec 并归档；每个子批独立验证 + 单独本地 commit（不 push）。

| 子批 | 范围 | 状态 |
|---|---|---|
| 1 | login-server 纵向试点 | 已完成（commit `ad0b4f61`） |
| 2 | 逐服推广（balance 已完成，本轮 gate-server，其余三服后续） | 2a 完成（`9f216d23`）、2b 本轮实施 |
| 3 | all-in-one 编排（`ServerDependencyGraph` 启动顺序 + `ServerStateManager` 状态流转 + 健康检查） | 后续 |
| 4 | common 层剩余生命周期注解全量收敛 + 各服显式装配收口 | 后续 |
| 5 | 可执行 jar 打包（maven-shade / assembly）+ 启动脚本修订 | 后续 |
| 6 | 验收升级（`StartupWithoutSpringTest` 全链路）+ 同步主 spec + 归档 | 后续 |

`CLUSTER` 的 MySQL + Redis 实现不在本 change（维持决策 3 显式失败，另开 change）；
`BattleMessageContext` / `BattlePlayer` 构造器时间源参数化亦不在（归档 change 另一后续项）。

## 决策 2：login-server 纵向试点的装配链（子批 1）

新建 `LoginRuntimeBootstrap`（`login-server/.../loginserver/bootstrap/`，实现 `ProcessController`），
作为 login-server **唯一**显式装配入口。`start(ServerConfig config, DeploymentMode mode)` 按序执行，
`close()` 严格逆序执行；`LoginServerApplication.main()` 只做「读配置 → 解析形态 → 调用 bootstrap.start → 注册 shutdown hook」。

启动顺序（SHALL 固定，不得依赖容器回调时序）：

1. `SDKConfig` → 显式 `init()`；`AuthService`（复用 `LoginServerConfiguration.authService()`）→ 显式 `init()`。
2. `NacosServiceDiscovery` / `NacosServiceRegistry` 显式构造并 `configure(config)`（见决策 3）。
3. 5 个 handler（复用 `LoginServerConfiguration` 的工厂方法）显式 `configure(...)` 注入
   `AuthService` / `ServiceDiscovery` / `lastwar.nacos.wait-timeout-ms`；
   `SDKConnector` 显式 `configure(SDKConfig)` 后 `init()`。
4. `LoginProcessGraphEntry`（复用 `LoginGraphEntryConfiguration.loginProcessGraphEntry(...)`，
   传入上述四个参数）→ 显式 `initializeGraph()`：构建 `DaggerLoginRootComponent`、暴露 handlers 集合、启动全局 actor。
5. 复用 `ExplicitCollectionConfig` 由 `graphEntry` 的 contribution 构造
   `MessageHandlerRegistry` / `MessageHandlerScanner`（显式 `scanAndRegister()`）/ `MessageDeserializerScanner`。
6. `LoginNettyServer`（复用工厂方法）`configure(config, port, host, mhs, mds, serviceRegistry)` → 显式 `start()`。

关闭逆序：`nettyServer.stop()` → `graphEntry.shutdownGraph()` →
`loginMessageHandler.shutdownBsAddrExecutor()` → `sdkConnector.destroy()` →
`serviceDiscovery.close()` → `serviceRegistry.close()`。

新建 `LoginShutdownTask`（`login-server/.../loginserver/bootstrap/`，顶层具名类，implements `Runnable`），
持有 `LoginRuntimeBootstrap` 并在 `run()` 调用 `close()`；`main()` 以
`Thread.ofVirtual().name("LoginServer-shutdown").unstarted(new LoginShutdownTask(bootstrap))` 注册。
按 `虚拟线程使用规则.md` 的 JVM 关闭钩子例外，必须显式命名；A10 禁 lambda，故用具名顶层类而非 lambda。
其它 6 服仍用 `NamedShutdownHook`，本轮不动（子批 2 各自收敛）。

**为何复用 `LoginServerConfiguration` / `LoginGraphEntryConfiguration` / `ExplicitCollectionConfig`**：
它们是 15.6 明确「已备好」的显式注册点，复用可避免 116 个工厂方法沦为死代码，也避免第二套装配入口（A2）。

## 决策 3：common 层最小支撑改动

login 链路依赖的 common 类当前全部字段无注入点，本轮补齐**显式配置方法**（不改构造器，
避免波及 7 个 Netty server 子类与其无参构造；构造器化按归档 change 决策 14.2 仍留后续子批）：

- `common/handler/VirtualThreadNettyServer.java`：新增 `configure(ServerConfig config, int port, String host,
  MessageHandlerScanner, MessageDeserializerScanner, ServiceRegistry)`，内部用 `ServerConfigXml` 的
  `intConfig` / `boolConfig` / `textConfig` 从 XML 快照读 `server.boss-threads`、`server.worker-threads`、
  `server.idle-time`、`spring.cloud.nacos.discovery.enabled`、`nacos.service.register.ip`、
  `lastwar.netty.auto-start`，显式赋值 8 个字段 + 3 个依赖；新增 `protected int port` 字段并把
  `getNettyPort()` 从 abstract 改为返回该字段（其它 5 个子类的 `@Override` 保持合法、本轮不接线）。
  删除 `start()` / `stop()` 上的 `@PostConstruct` / `@PreDestroy`（方法名不变，由装配器显式调用）。
- `common/registry/nacos/NacosServiceRegistry.java` / `NacosServiceDiscovery.java`：各新增
  `configure(ServerConfig config)`，从 XML 读 `spring.cloud.nacos.discovery.server-addr` / `namespace` /
  `group` / `enabled` 与 `nacos.service.register.ip`；删除 `close()` 上的 `@PreDestroy`。
  Nacos-only 语义、tcpReady 等待、命名空间不变（A4、决策 8）。
- `common/scanner/MessageHandlerScanner.java`：删除 `scanAndRegister()` 上的 `@PostConstruct`，
  方法保留并由装配器显式调用。
- `login-server/LoginNettyServer.java`：删除 private `loginServerPort` / `loginServerHost` 与
  `getNettyPort()` / `getNettyHost()` 重写，改用基类 `port` / `serverHost`（由 `configure` 注入）。

`lastwar.netty.auto-start=false` 时 `start()` 直接返回（现有逻辑），SHALL NOT bind 端口、SHALL NOT 注册 Nacos，
这是子批 1「可控门禁」的基础；门禁测试以此构造 `ServerConfig` 快照，全链路仍完整执行。

## 决策 4：生命周期收敛范围

子批 1 收敛 **login 链路实际触及** 的注解，共 11 处：

- login-server 侧 7 处：`SDKConfig.init()`、`AuthService.init()`、`SDKConnector.init()` / `destroy()`、
  `LoginMessageHandler.shutdownBsAddrExecutor()`、`LoginProcessGraphEntry.initializeGraph()` / `shutdownGraph()`
  删除 `@PostConstruct` / `@PreDestroy`，方法保留由 `LoginRuntimeBootstrap` 显式调用。
- common 侧 4 处：`VirtualThreadNettyServer.start()` / `stop()`、`MessageHandlerScanner.scanAndRegister()`、
  `NacosServiceRegistry.close()` / `NacosServiceDiscovery.close()`（共 5 个注解，按文件计 3 类）。

其余 5 服与 common 其它类的注解留子批 2/4 各自收敛（其它服本来就无容器触发，提前删除无行为收益）。
既有 `LoginProcessGraphSmokeTest` 的 `@DisplayName` 中「@PostConstruct / @PreDestroy」字样按
`Java代码格式规范.md` 规则 29 同步改为「显式 init / close」。
`SceneProcessGraphAlignmentTest` 断言的是 scene 侧 `shutdownGraph()` 的 `@PreDestroy`，本轮不触碰，不冲突。

## 决策 5：可控门禁与真红验证

新建 `LoginRuntimeWiringTest`（`login-server/src/test/java/.../loginserver/bootstrap/`，
方法名带 scenario 引用，符合 config.yaml rules.tasks 的 requirement → scenario → test 追溯）：

| 测试 | 对应 Scenario | 断言 | 真红方式（必须 FAIL） |
|---|---|---|---|
| `scenarioS4_startAndCloseBuildsFullGraph` | S4 | `start()` 后 `graphEntry.getGlobalActor()` 非空且 running；`close()` 后不再 running | 让 `LoginRuntimeBootstrap.start()` 跳过 `initializeGraph()` → 断言 FAIL |
| `scenarioS5_noContainerLifecycleAnnotations` | S5 | 静态扫描 login 链路 11 个类的源码，`@PostConstruct` / `@PreDestroy` 计数为 0 | 给 `SDKConfig.init()` 加回 `@PostConstruct` → FAIL |
| `scenarioS6_autoStartDisabledDoesNotBind` | S6 | 以 `lastwar.netty.auto-start=false` 的 `ServerConfig` 快照跑完整 `start()` + `close()`，无异常、`serverChannel` 仍为 null | 让 `VirtualThreadNettyServer.start()` 忽略 `nettyAutoStart` 直接 bind → FAIL |

真红均要求「在旧/坏行为下 FAIL」，符合 config.yaml rules.tasks 第 113-115 行的语义锁要求。
真实 Nacos 注册与 TCP 端口冒烟留人工（用户裁定②），CI 不依赖外部 8848 与端口占用。

## 决策 6：CLUSTER 与打包边界

`DeploymentModeFactory` 维持决策 3：`CLUSTER` 显式抛 `UnsupportedOperationException`，
SHALL NOT 静默降级到 SQLite / 返回 null（A4）。MySQL + Redis 实现另开 change，本 change 不纳入。
可执行 jar 打包（maven-shade / assembly）纳入子批 5，本轮不实施；`scripts/cmd/start-*.bat` 与
`Dockerfile` 的 `-exec.jar` 命名陷阱随子批 5 一并核对。

## 新类落点（对照 `BattleSession拆分开发规则.md` 4.2 / A10）

| 新类 | 目录 | 契约 | 落点理由 |
|---|---|---|---|
| `LoginRuntimeBootstrap` | `login-server/src/main/java/.../loginserver/bootstrap/` | `ProcessController` | 进程级入站编排与启动入口，属 controller 层；与既有 `LoginProcessGraphEntry` 同包，依赖单向向下（引用 service / dao 实现类，不引用上层契约）。**一文件一主体**，无嵌套类型 / lambda / 匿名类 / enum-switch。 |
| `LoginShutdownTask` | `login-server/src/main/java/.../loginserver/bootstrap/` | 无（顶层具名 `Runnable`） | 关闭回调具名类，替代 lambda（A10）；不声明四层契约，避免与 controller 归属混淆。 |
| `LoginRuntimeWiringTest` | `login-server/src/test/java/.../loginserver/bootstrap/` | 测试 | 与被测 `LoginRuntimeBootstrap` 同包，可访问包级查询方法；测试方法带 `scenarioS4/S5/S6` 引用。 |

改动文件清单（子批 1，共 15 个）：

- common（4）：`VirtualThreadNettyServer.java`、`NacosServiceRegistry.java`、
  `NacosServiceDiscovery.java`、`MessageHandlerScanner.java`
- login-server 主代码（10）：`LoginRuntimeBootstrap.java`（新）、`LoginShutdownTask.java`（新）、
  `LoginServerApplication.java`、`LoginProcessGraphEntry.java`、`LoginServerConfiguration.java`、
  `SDKConfig.java`、`AuthService.java`、`SDKConnector.java`、`LoginMessageHandler.java`、
  `LogoutMessageHandler.java`、`PasswordResetHandler.java`、`RegisterMessageHandler.java`、
  `TokenValidationHandler.java`、`LoginNettyServer.java`（此处 14 个，含复用配置类的注释订正）
- login-server 测试（1 新 + 1 改）：`LoginRuntimeWiringTest.java`（新）、`LoginProcessGraphSmokeTest.java`（DisplayName 订正）

> 精确文件清单以 tasks.md 为准；每个新增/修改 Java 文件 SHALL 保持单一顶层类型、禁 lambda /
> 方法引用 / 匿名类 / 嵌套类型 / enum-switch，并由 `check_hotswap_shape.py --all` 校验。

## 对抗验证清单（真红要求）

| 编号 | 破坏点 | 期望 FAIL |
|---|---|---|
| V1 | `LoginRuntimeBootstrap.start()` 跳过 `initializeGraph()` | `scenarioS4_startAndCloseBuildsFullGraph` FAIL |
| V2 | 给 `SDKConfig.init()` 恢复 `@PostConstruct` | `scenarioS5_noContainerLifecycleAnnotations` FAIL |
| V3 | `VirtualThreadNettyServer.start()` 忽略 `nettyAutoStart` | `scenarioS6_autoStartDisabledDoesNotBind` FAIL |
| V4 | `LoginServerApplication.main()` 重新引入 `SpringApplication.run` | `StartupWithoutSpringTest` / classpath 门禁 FAIL（沿用归档 change V3） |
| V5 | `configure` 只读配置不赋值字段 | 装配断言（port / host / nacosEnabled 非默认值）FAIL |

## Architecture Principles Compliance（逐条 1-18）

| # | 检查项 | 判定 |
|---|---|---|
| 1 | SRP 单一职责 | Satisfied — `LoginRuntimeBootstrap` 只做装配与生命周期编排；具体构造复用既有 `*Configuration` 工厂，网络监听仍归 `VirtualThreadNettyServer`，全局 actor 仍归图入口。 |
| 2 | OCP 开闭 | Satisfied — 其余 5 服按同一模板新增各自的 bootstrap，不修改 common 基类的抽象契约；`configure(...)` 是新增扩展点，不改已有 `start()` / `stop()` 语义。 |
| 3 | LSP 里氏替换 | Satisfied — `getNettyPort()` 由 abstract 改为返回基类字段，其它 5 个子类的 `@Override` 仍合法且行为不变；`LoginNettyServer` 去掉重写后行为由 `configure` 注入值决定，可安全替换。 |
| 4 | DIP 依赖倒置 | Satisfied — 装配器依赖 `ServiceDiscovery` / `ServiceRegistry` / `SimpleMessageHandler` 等接口，具体实现由显式工厂构造；未引入对具体实现的静态反查。 |
| 5 | ISP 接口隔离 | Satisfied — 新增类仅实现 `ProcessController` 空标记契约（或 `Runnable`），不向既有接口追加方法；三套四层契约互斥规则遵守。 |
| 6 | LoD 迪米特 | Satisfied — 装配器只与直接依赖交互（工厂方法、`configure`、显式 init/close），不下探到对象的内部字段链；字段注入由各对象自己的 `configure` 承担。 |
| 7 | CARP 组合复用 | Satisfied — 装配用组合（持有实例 + 显式传参），未用继承承载业务装配逻辑。 |
| 8 | A1 BattleSession 边界 | Not applicable — 不触碰 `BattleSession` 与战斗逻辑。 |
| 9 | A2 业务单例由图持有 / 无 Spring | Satisfied — 无 `static INSTANCE` / `getInstance()` / 容器反查；进程级对象由显式启动壳一次性构造并交给编译期 Dagger 图；`@Value` / `@Autowired` / `@Bean` / `@Component` 零新增；配置构造期从 XML 一次性读取。 |
| 10 | A3 虚拟线程走 VirtualExecutors | Satisfied — 未新增虚拟线程创建；shutdown hook 沿用 `Thread.ofVirtual().name(...)` 显式命名的 JVM 关闭钩子例外；`SDKConnector` / `LoginMessageHandler` 的 executor 仍由 `VirtualExecutors` 创建。 |
| 11 | A4 无静态兜底 / 静默降级 | Satisfied — `CLUSTER` 维持显式 `UnsupportedOperationException`；Nacos 禁用仍抛 `IllegalStateException`；`nettyAutoStart=false` 是显式配置开关而非降级兜底，语义不变。 |
| 12 | A5 路由唯一归属 | Not applicable — 不改消息路由。 |
| 13 | A6 移植完整性 | Not applicable — 纯 Java 工程化改造，无 C++ 语义移植。 |
| 14 | A7 ID 与线格式 | Not applicable — 不触碰 ID 生成与线格式。 |
| 15 | A8 序列化契约 | Not applicable — 不改 msgpack / protobuf 线格式。 |
| 16 | A9 只读外部源码 | Satisfied — 未触碰 `cpp_lastwar` / `unity_lastwar`。 |
| 17 | A10 一文件一主体 / 禁 lambda | Satisfied — 2 个新类均为单一顶层类型，无嵌套类 / 匿名类 / lambda / 方法引用 / enum-switch；`LoginShutdownTask` 正是为替代 lambda 而建；`check_hotswap_shape.py --all` 硬门禁校验。 |
| 18 | A10 P1/P5/P6 结构变更 | Touched & Disclosed — 本 change 新增方法（`configure` / `start` / `close` / 装配器方法）、新增字段（`VirtualThreadNettyServer.port`）、删除 `LoginNettyServer` 两个 private 字段与重写方法，属 P1 结构变更。按 `JVM热更友好编码规范.md` §3.2，日常停服更新允许；**本 change 明确属停服更新范围（15.6 原注）**，SHALL NOT 作为热更 patch 发布；patch 前须由 `check_hotswap_structural_diff.py --patch-mode` 阻断并改为停服更新。 |

## 决策 7：balance-server 纵向试点的三处差异（子批 2a）

balance-server 与 login 模板有三处差异，开工前实证后按下述方式处理：

1. **ServerManager 循环依赖**：`ServerManager` 由 `BalanceSingletonModule.provideServerManager` 构造，
   4 个 handler（`HealthCheckHandler` / `LoadBalanceHandler` / `ServerListHandler` / `ServerStatusHandler`）
   依赖它，而 `BalanceProcessGraphEntry` 构造又需要 `List<SimpleMessageHandler>`。原 Spring 用
   `@Lazy` 绕行（8.2c-8b 冒烟实证 `BeanCurrentlyInCreationException`）。去容器后改装配顺序破环：
   先以空 handler 集合构建图 → `initializeGraph()` 取回图持有的 `ServerManager`
   → 再构造 4 个 handler → 用 `new ExplicitHandlerCollection(handlers)` 显式集合注册
   （`ExplicitCollectionConfig` 注释允许「只替换该装配点的元素来源」）。
   SHALL NOT 改 seed / Dagger module，SHALL NOT 在壳内 `new` 第二个 `ServerManager`。
2. **Netty 端口注入**：`BalanceNettyServer` 原为带参构造 + 重写 `getNettyPort()` / `getNettyHost()`，
   与基类 `configure` 注入冲突；按子批 1 同法删除子类字段与重写，
   `BalanceServerConfiguration.balanceNettyServer(...)` 改为无参工厂方法。
3. **可控门禁的 Nacos 隔离**：`ServerManager.init()` 会订阅 Nacos，balance 装配入口提供
   包级构造器显式传入 `ServiceDiscovery` / `ServiceRegistry`，测试传 Mockito mock，
   SHALL NOT 真连 Nacos；公共构造器由 XML 配置构造真实 Nacos 客户端。

`BalanceProcessGraphEntry` 的 2 处、`BalanceLoginHandler` 的 1 处生命周期注解收敛为显式
init/close，由 `BalanceRuntimeBootstrap` 按启动顺序/逆序调用；`BalanceShutdownTask` 为具名顶层
关闭钩子类（A10）。`BalanceRuntimeWiringTest` 与 login 门禁同构（S4 / S5 / S6 + 真红 V1~V5）。

## 决策 8：gate-server 纵向试点的三处差异（子批 2b）

gate-server 无 balance 式的循环依赖（handler 都在图之前构造完毕），但有三处装配差异：

1. **共享连接管理器**：`ServerConnectionManager` 由 `GateConnectionManagerConfig` 经
   `SharedServerConnectionEventLoopGroup` 显式构造，同一实例供 `GateServerConnector`、
   `GateNettyServer` 与图入口三者使用；事件循环组在 `close()` 里显式 `destroy()`。
   该 common 类仍带 `@jakarta.annotation.PreDestroy` 全限定名注解（不在 gate-server 五处之内），
   留子批 4 全库收敛，本轮仅显式调用其销毁逻辑。
2. **两处自定义 init**：`GateNettyServer.init()`（注册服务器间消息处理器）与
   `GateServerConnector.init()`（订阅 Nacos 依赖服务、启动心跳）原为 `@PostConstruct`，
   由 `GateRuntimeBootstrap` 显式调用；`GateServerConnector.shutdown()` 同理。
   `GateServerConnector.configure(...)` 显式注入 `nacosEnabled` / `serviceDiscovery`
   （基类 protected 字段）与 gsid / 注册密码，SHALL NOT 改 common 基类。
3. **可控门禁的 Nacos 隔离**：与 balance 同构，装配入口提供包级构造器注入客户端，
   测试用 Mockito mock；`GateServerConnector.init()` 的 `subscribe` / `getHealthyInstances`
   走 mock，不真连 Nacos；`startHeartbeat()` / `stopHeartbeat()` 成对执行。

`GateNettyServer` 删除 private port/host 字段与 `getNettyPort()` / `getNettyHost()` 重写，
改用基类 `configure` 注入；2 个带 `@Inject GateNettyServer` 的 handler 补 `configure(...)`
显式注入。用户指明的 gate-server 5 处 `@PostConstruct` / `@PreDestroy`
（`GateProcessGraphEntry` 2 / `GateServerConnector` 2 / `GateNettyServer` 1）全部收敛。
`GateRuntimeWiringTest` 与 login / balance 门禁同构（S4 / S5 / S6 + 真红 V1~V5）。

## 决策 9：central-server 骨架接线与 Repository 缺口登记（子批 2c）

用户裁定（2026-11-23）：本轮采用「骨架 + 登记缺口」——17 处生命周期注解收敛、
建立 `CentralRuntimeBootstrap` 双端口接线与 `main()` 接线、可控门禁测试；
9 个 `CrudRepository` 子接口以 null 占位并登记后续 change 补原生 JDBC 实现，
运行期触发相关业务可能 NPE，需如实登记，SHALL NOT 在本轮静默兜底或把「未实现」记成「已对齐」。

central-server 与前三服的三处差异：

1. **双端口 Netty**：`CentralNettyServer`（主端口 60001，接 SceneServer）与
   `CentralGsNettyServer`（GS 端口 60002，接 GateServer）分别经基类 `configure`
   注入各自 port；`getServiceName()` / `getFixedInboundPeer()` 保留各自角色语义，
   SHALL NOT 共用端口；两者都在 `close()` 里显式 `stop()`。
2. **17 处显式 init/close**：配置管理器（`CentralServerConfig` / `MapLogicCfgManager` /
   `Cs*CfgManager`）、`JdbcStatusRepository.init()`、`AsyncPersistenceManager.start()` / `stop()`、
   `UserStatusService` / `MatchmakingService` / `BattleAchievementFacade` 的 init、
   `QuestBootstrap.ensureDefaultBattleQuests()`、`CentralServerConnector.init()` / `shutdown()`、
   `CentralProcessGraphEntry.initializeGraph()` / `shutdownGraph()`、`BattleManager.destroy()`，
   全部由 `CentralRuntimeBootstrap` 按启动顺序 / 逆序显式调用，SHALL NOT 依赖容器回调。
3. **持久层地基缺口（关键）**：去 JPA 后 9 个 `extends CrudRepository` 子接口
   （`QuestRepository` / `GuildRepository` / `InventoryRepository` 等）无实现类，
   原由 Spring Data 动态代理生成；`GuildManager` / `InventoryManager` / `QuestManager` /
   `QuestBootstrap` 依赖它们。本轮以 null 占位保证装配链路在可控门禁下可达，
   `CentralMiscConfiguration` 与 `CentralRuntimeBootstrap` 的类 Javadoc 显式登记缺口，
   SHALL 另开 change 补原生 JDBC 实现并去掉占位（不放进本 change）。

`SharedServerConnectionEventLoopGroup` → `ServerConnectionManager` 单实例供连接器与图入口共用，
`close()` 显式 `destroy()`（common 类的 `@PreDestroy` 全限定名注解留子批 4 收敛）。
5 个 handler（`MatchmakingHandler` / `RankingHandler` / `ServerStatusHandler` /
`UserMessageHandler` / `ReportGCMsgHandler`）补 `configure(...)` 显式注入 service；
`CentralServerConnector.configure(boolean, ServiceDiscovery)` 显式注入 Nacos 开关与发现客户端。
`CentralRuntimeWiringTest` 与前三服门禁同构（S4 / S5 / S6 + 真红 V1~V5），
`scenarioS6` 额外断言双端口均注入且 `auto-start=false` 时两端口都不 bind。
可控门禁的 SQLite 走 `target/` 下临时文件库（`:memory:` 会因 `JdbcTemplate` 每操作新开连接而丢表）。

## 决策 10：scene-server 骨架接线与 @Inject 地基缺口登记（子批 2d）

用户裁定（2026-11-23）：沿用决策 9 的「骨架 + 登记缺口」——9 处生命周期注解收敛、
建立 `SceneRuntimeBootstrap` 装配入口与 `main()` 接线、可控门禁测试；
约 90 个类、100+ 处 `@Inject` 字段与配置值精确化登记后续 change，
运行期触发相关业务可能 NPE，如实登记，SHALL NOT 静默兜底。

scene-server 与前三服的差异：

1. **最大的装配面**：`main()` 原为空壳；`ProcessGraphEntry`（图入口，类名无 Scene 前缀）用
   Lombok `@RequiredArgsConstructor` 吃 24 个进程级对象，由 7 个显式工厂配置类
   （`SceneConfigManagerConfiguration` / `SceneRuntimeConfiguration` / `SceneMiscConfiguration` /
   `SceneServiceConfiguration` / `SceneHandlerConfiguration` / `SceneGraphEntryConfiguration` /
   `SceneConnectionManagerConfig`）逐项构造；`List<SimpleMessageHandler>` 由 34 个 handler 工厂方法
   + `GateServerHandler` 组成。`SceneRuntimeBootstrap` 复用这些工厂，SHALL NOT 另造全局结构。
2. **9 处显式 init/close**：`SsLocalCfgManager.init()`、`GateServerManager.init()/destroy()`、
   `SceneServerConnector.init()/shutdown()`、`SceneCfgSyncService.init()/destroy()`、
   `ProcessGraphEntry.initializeGraph()/shutdownGraph()`，由装配入口按启动顺序 / 逆序显式调用。
   9 处注解分布在 5 个文件，另有 4 处 Javadoc「仍由 Spring 处理」过时措辞按规则 29 订正。
3. **装配链必需的配置值注入**：`GateServerManager.configure(port, password)`、
   `SceneServerConnector.configure(nacosEnabled, ServiceDiscovery)`、
   `SceneNettyServer.configure(GateServerManager)`；`SceneCfgSyncService` 的 6 个构造参数
   （ssid/host/port/userpwd）与 Netty 端口/host 从 `ServerConfig.xml` 的 `scene.server.*` 显式读取。
   `SceneNettyServer` 删除 private port/host 与 `getNettyPort()/getNettyHost()` 重写，改用基类 `configure`。

**关键地基缺口（登记，不本轮实施）**：去 Spring 后约 90 个类、100+ 处 `@Inject` 字段
由显式工厂 `new` 出来的对象持有，无注入来源（各 `Scene*Configuration` 类注释仍写
「@Autowired 字段由 Spring 对 @Bean 返回对象处理」，已按规则 29 订正为「登记后续 change」）；
`SceneProcessConfig.miniBattleObjNum` 无注入点、保持默认 0。二者属归档 change 遗留的
运行期功能完整性问题，SHALL 另开 change 补构造注入与配置值精确化；本轮只保证可控门禁下
装配链路可达。

**可控门禁的 Nacos 隔离**：`NacosAwareConnector.initializeConnections()` 在
`nacosEnabled=false` 时抛 `IllegalStateException`（非跳过），故门禁配置保持
`spring.cloud.nacos.discovery.enabled=true` 并注入 mock `ServiceDiscovery`，
`subscribe` / `getHealthyInstances` 走 mock（返回 null 走 else 分支、不 NPE），
不真连 Nacos；`lastwar.netty.auto-start=false` 避免 bind。
`SceneRuntimeWiringTest` 与前三服门禁同构（S4 / S5 / S6 + 真红 V1~V5），
S4 断言全局 actor 启停、S6 断言 port 50001 注入且不 bind。

## 决策 11：robot-client 客户端形态的装配与可控门禁（子批 2e）

用户裁定（2026-11-23）：逐服推广最后一服，本轮只做 2.1e；前 5 服模板按客户端形态适配。

robot-client 与前 5 服的**形态差异**：它是连 Gate 的客户端，`NettyRobotClient` 主动外连，
**没有 Netty 监听端口、没有 bind、没有 port/host 注入**；因此前 5 服 S6 的「auto-start=false
不 bind + port 注入」不可直接套用，需换成客户端可观测口径。

1. **2 处注解收敛**：`RobotProcessGraphEntry.initializeGraph()` 的 `@PostConstruct` 与
   `shutdownGraph()` 的 `@PreDestroy` 删除，方法与包级 `getGlobalActor()` 保留；
   4 处 Javadoc / DisplayName 过时措辞（「在 Spring 容器装配完成后」「@PostConstruct 启动」等）
   按规则 29 订正。既有 `RobotProcessGraphSmokeTest` / `RobotHandlerCollectionTest` 本就显式
   调用 `initializeGraph()` / `shutdownGraph()`，删除注解不影响断言。
2. **main 与关闭钩子**：`RobotClientApplication.main()` 原为空壳（只打日志），
   旧 `run(String...)`（CommandLineRunner 风格，带 2 个 `@Inject` 字段）全库零调用点，
   按死代码删除并把启动链路收进 `RobotRuntimeBootstrap`；已有顶层 `RobotShutdownHook`
   复用改造为持有 `RobotRuntimeBootstrap`、调 `close()`（避免新建重复概念、避免删文件）。
3. **装配链**：复用 `RobotServerConfiguration`（3 个无参工厂）与
   `RobotGraphEntryConfiguration.robotProcessGraphEntry(properties, watcher, manager)`（3 参），
   经 `ExplicitCollectionConfig` 注册 `MessageHandlerScanner` / `MessageDeserializerScanner`；
   `initializeGraph()` 在 `RobotClientProperties.enabled=true` 时构建 Dagger 图并启动全局 actor。
   装配链必需的 5 处 `@Inject` 字段（`RobotClientManager` 4 + `NacosServiceWatcher` 1）
   由装配入口经 `configure(...)` 显式注入；`RobotClientApplication` 的 2 处随 `run()` 删除消除，
   不额外登记大缺口。
4. **auto-connect 开关（关键）**：`RobotClientManager.initialize()` 会 `watcher.start()` 订阅
   Nacos 3 个服务 + `awaitTcpReady("login-server", 60s)` 阻塞等待 + 启动 3 个定时任务，
   可控门禁绝不能调用。新增 `lastwar.robot.auto-connect`（默认 true）：true 时按原启动链路
   执行 `manager.initialize()` 并按 `initialCount` 创建初始机器人；false 时只构建装配图、
   不发起任何 Nacos 订阅 / TCP 连接。`robot.client.enabled` / `service-wait-timeout-ms` 等键
   从 `ServerConfig.xml` 显式读取（新增 3 个键）。
5. **可控门禁的 S6**：以 `auto-connect=false` 下 `RobotClientManager.isRunning()==false`、
   `getRobotCount()==0`、`RobotClientProperties.isEnabled()==true` 作为「未真连」的可观测断言，
   替代「不 bind」；mock `ServiceDiscovery` 隔离 Nacos，且把 `service-wait-timeout-ms` 置 0，
   使真红 V3（忽略开关误触 `initialize()`）经 `awaitTcpReady` 的 `timeoutMs<=0` 快速失败、
   不阻塞 60s。`RobotRuntimeWiringTest` 与前三服门禁同构（S4 / S5 / S6 + 真红 V1~V5）。

**已知缺口（登记）**：完整 `robot.client.*` 配置值（初始机器人数量、登录/网关地址、
默认机器人账号等）暂沿用 `RobotClientProperties` 默认值，SHALL 另开 change 从 XML 精确注入，
本轮只保证可控门禁下装配链路可达。CLUSTER 形态按决策 3 显式失败。

## 决策 12：all-in-one 编排骨架与 skipTests 门禁（子批 3）

用户裁定（2026-11-23）：全库实测后沿用「骨架 + 登记缺口」。all-in-one 与前六服是**编排层**而非
单服：没有自己的 Netty 端口，`ServerDependencyGraph.getStartupOrder()` 覆盖 5 个核心服
（LOGIN / BALANCE / CENTRAL / GATE / SCENE，不含独立客户端 robot），由单进程按拓扑序编排。

1. **4 处生命周期注解收敛**：`ServerStateManager.initialize()` 的 `@PostConstruct`、
   `ServerHealthChecker.init()` 的 `@PostConstruct` / `destroy()` 的 `@PreDestroy`、
   `AllInOneRobotConfig.shutdownRobotInitExecutor()` 的 `@PreDestroy`，删除后由
   `AllInOneRuntimeBootstrap` 按启动顺序 / 逆序显式调用；`ServerHealthChecker` 的 2 处
   `@Inject` 与 `AllInOneRobotConfig` 的 2 个无注入字段经 `configure(...)` 显式注入。
   4 处 Javadoc / 日志过时措辞（`@ComponentScan`、`ApplicationContext` 按名查找、
   去 Web 后仍打印「HTTP Server on port 8088」）按规则 29 订正。
2. **编排入口**：新建 `AllInOneRuntimeBootstrap`（`bootstrap/` 包，ProcessController）、
   `AllInOneShutdownTask`、`AllInOneRuntimeWiringTest`；`AllInOneApplication.main()` 由空壳接线。
   复用 `AllInOneConfiguration` 的 4 个显式工厂构造依赖图 / 状态管理器 / 健康检查器 / 启动监听器；
   按 `getStartupOrder()` 构造 5 个 `XxxRuntimeBootstrap`（各服 public 构造器，只构造不 start）、
   `ServerStateManager.registerServerBean(...)` 注册、按状态机合法转换推进到 RUNNING，
   最后 `AllInOneStartupListener.onApplicationReady()` 校验「拓扑序完整 + 依赖先就绪 + 五服 bean
   已注册」（复用既有断言，SHALL NOT 另造校验）。`ServerType` 分派用 `if-else` 链、
   SHALL NOT 用 enum-switch / lambda（A10）。
3. **skipTests 门禁（关键）**：`all-in-one/pom.xml` 的 surefire 硬编码 `skipTests=true`，
   实测连 `-Dtest` 定向都显示 `Tests are skipped.`，3 个既有测试 + 新门禁都不执行。
   本轮去掉该配置使门禁可执行；`AllInOneLayerContractTest` 与 `AllInOneStartupListenerTest`
   的「默认跳过」Javadoc 按规则 29 订正为随全量 surefire 执行。
4. **可控门禁的 auto-start 开关**：`lastwar.netty.auto-start` 默认 true 时按原链路调各
   `RuntimeBootstrap.start(config, mode)`（bind 端口 + 订阅 Nacos）、拉起健康巡检与 robot 集成；
   false 时只构造并注册装配入口、不发起任何 TCP bind / Nacos 订阅 / 健康巡检。
   S6 以「autoStart=false + `ServerHealthChecker.isRunning()==false` + 5 个 bean 已注册」
   替代前几服「不 bind」；S4 断言 5 服状态推进到 RUNNING。

**已知缺口（登记，不本轮实施）**：5 个子服 public 构造器创建真实 Nacos 客户端、包级 mock
构造器跨模块不可见；all-in-one 端口映射（central 6001 等）与独立部署不同；真实多服启动链路、
robot 集成、`AllInOneImportConfiguration` 空壳清理 SHALL 另开 change。本轮只保证可控门禁下
编排链路可达。CLUSTER 形态按决策 3 显式失败。

## 决策 13：common 层生命周期全量收敛与静态门禁升级（子批 4）

用户裁定（2026-11-24）：本轮只做子批 4。开工前全库实测 `src/main` 的生命周期注解只剩
2 处真实注解（`SharedServerConnectionEventLoopGroup.destroy()` 与
`ServerConnectionManager.destroy()` 的全限定名 `@jakarta.annotation.PreDestroy`）与 4 处
central-server Javadoc 过时措辞；六服 43 处已在子批 1/2 收敛、all-in-one 4 处在子批 3 收敛。

1. **2 处注解清零**：删除两处 `@jakarta.annotation.PreDestroy`，`destroy()` 方法名与行为保留。
   实证 `NacosAwareConnector.shutdownConnections()` 只做 Nacos 退订，并不覆盖
   `ServerConnectionManager.shutdown()`（停心跳 / 关调度器 / 关连接池），因此删注解后
   SHALL 补显式调用，否则运行期资源泄漏，不能靠删注解了事。
2. **显式关闭收口**：`GateRuntimeBootstrap` / `CentralRuntimeBootstrap` 把原 `start()` 内的
   `connectionManager` 局部变量提升为字段（scene 已有字段），3 个 `close()` 在
   `sharedEventLoopGroup.destroy()` 之前按逆序显式调用 `connectionManager.destroy()`；
   login / balance / robot / all-in-one 编排层不持有连接管理器，无需改动。
3. **Javadoc 订正（规则 29）**：4 处 central 的「`@PostConstruct` 建图后调用 / `@Value` 与
   `@PostConstruct` 由容器处理」改为「显式调用」；另订正本轮直接触及的
   `ServerConnectionManager` 类 Javadoc（`@Component` / Spring 上下文 / `@Bean`）与
   `SharedServerConnectionEventLoopGroup` 的「本 bean」措辞。改后全库 `src/main` 的
   `PostConstruct|PreDestroy|jakarta.annotation` 实测 0 命中。
4. **静态门禁升级（4.2）**：新建 `common/.../di/NoContainerLifecycleAnnotationsTest`，沿用
   `ProductionSourcesWithoutSpringTest.repoRoot()` 的全库扫描模式，两个 scenarioS5 方法：
   - `scenarioS5_productionSourcesDeclareNoLifecycleAnnotations`：扫描 9 个模块 `src/main/java`，
     注解行（含全限定名）与生命周期注解 import 一律判失败，不限于各服 `RuntimeWiringTest`
     的局部类清单；
   - `scenarioS5_connectionManagersAreClosedExplicitly`：扫描所有 `*RuntimeBootstrap.java`，
     引用了 `ServerConnectionManager` 却未显式调用 `connectionManager.destroy()` 即失败。
   A10：单一顶层类型、显式迭代器循环，无 lambda / 匿名类 / 嵌套类型 / enum-switch。

**已知缺口（登记，不本轮实施）**：全库另有 20+ 处 Spring 相关 Javadoc 过时措辞
（`@ComponentScan` / `@Autowired` / `@Value` / `ApplicationContext` /「Spring 上下文」等），
分散在 all-in-one / gate / login / robot / common / scene 各模块，属「去 Spring 措辞清理」
独立主题，SHALL 另开 change 或随子批 6 处理，本轮不扩散。静态门禁只覆盖 `src/main`，
`src/test` 里的 `jakarta.annotation` import 属测试反射断言、按 A10 豁免保留。
本轮无 C++ 语义变更。CLUSTER 形态按决策 3 显式失败。

## 决策 14：可执行 jar 打包与启动脚本全量同步（子批 5）

用户裁定（2026-11-24）：`maven-shade-plugin` + `-exec.jar`，7 个带 `main()` 的模块都打；
脚本与生成器全量同步（含两个历史 Python 生成器，避免重新生成时写回旧命名）。
实测起点：`spring-boot-maven-plugin` 与 `<classifier>exec</classifier>` 已在归档 change 删除，
等于从零补可执行 jar；5 个 `start-*.bat` 仍是 `mvn spring-boot:run`，
shell / Docker / 两个生成器约 50 处写 `xxx-server-1.0.0.jar` +
`--spring.profiles.active=dev`。

1. **root `pluginManagement` 统一 shade 配置**：`maven-shade-plugin` 3.6.0，
   `shadedArtifactAttached=true` + `shadedClassifierName=exec` + `createDependencyReducedPom=false`，
   `ManifestResourceTransformer` 的 `mainClass` 取 `${exec.mainClass}` 属性，
   `ServicesResourceTransformer` 合并 `META-INF/services`，filter 排除签名文件与
   `module-info.class`。产物 `xxx-1.0.0-exec.jar`，SHALL NOT 覆盖普通 jar。
2. **7 个模块各加 `<exec.mainClass>` 属性 + shade 插件声明**（login / balance / gate /
   central / scene / robot / all-in-one），属性与真实 main 类 FQN 一一对应；
   顺带修正 `scene-server/pom.xml` 里 `exec-maven-plugin` 的旧包名
   `...scene.server.SceneServerApplication`（CODEBUDDY.md 已知陷阱 4）。
3. **脚本/生成器全量同步**：`scripts/cmd/start-*.bat`（含 simple / test-client）由
   `mvn spring-boot:run` 改为 `java -jar target\xxx-1.0.0-exec.jar --mode=ALL_IN_ONE`，
   去掉 `e:/learn/...` 硬编码路径与不存在的 `com.lastwar.*` 旧类；
   `start-all.sh` / `stop-all.sh` / `Dockerfile` / `docker-compose.yml` /
   `organize_project.py` / `update_docker.py` 的 jar 命名改 `-exec.jar`、
   `--spring.profiles.active=dev` 改 `--mode=ALL_IN_ONE`，生成器内嵌 compose 模板补显式 mode。
   `stop-all.sh` 的 `pkill -f` 精确匹配字符串同步为 `-exec.jar`（否则匹配不到新进程名）。
4. **可控验收**：新建 `ExecutableJarPackagingTest`（3 个 scenarioS4 方法）检查
   root/7 模块打包配置、13 个脚本的旧命名与 Spring 残留、启动命令的显式 mode；
   产物冒烟用 `java -jar ... --mode=CLUSTER`（决策 3 显式失败、不连 Nacos / 不 bind），
   `--mode=ALL_IN_ONE` 的真实 Nacos/TCP 冒烟留人工。7 个 jar 均验证 MANIFEST 的
   `Main-Class` 正确、classpath 完整、显式 CLUSTER 失败、输出无 Spring 字样。

**已知缺口（登记，不本轮实施）**：`scripts/run_test.bat` / `scripts/shell/run_test.sh` 仍用
`mvn spring-boot:run` 与不存在的 `com.lastwar.*` / `robot.client.*` 旧类，属历史测试脚本、
不在用户裁定的全量清单内；`Dockerfile` / `docker-compose.yml` 的 8081-8085 端口映射与
真实端口（31001 / 40001 / 50001 / 60001 / 70001）不符，属决策 12 登记的端口映射缺口。
SHALL 另开 change 处理。本轮无 C++ 语义变更。

## 验收口径与提交

- 定向：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"` 后
  `mvn -pl login-server -am -Dtest=LoginRuntimeWiringTest,LoginProcessGraphSmokeTest,LoginServerLayerContractTest,LoginMessageHandlerExecutorTest test`。
- 全量：`mvn clean test`（与定向基于同一 commit）、`mvn clean install -DskipTests`、
  `python scripts/ci/check_all.py`（8 步）、`python scripts/ci/check_hotswap_shape.py --all`、
  `openspec validate --changes` / `--specs`、`git diff --check`、编码/行尾终检（UTF-8 无 BOM、Java CRLF、XML·md LF）。
- 每个验证任务勾选时记录：命令、退出码、用例数、被验证树的 commit hash。
- 真红 V1~V5 须逐条实测并记录，不得只写「通过」。
- 纯 Java 工程化改造、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- 子批 1 完成后单独本地 commit（不 push），change 保持活动；全部 6 子批完成后才同步主 spec 并归档。
