# Design

## Context

现状与动机见 `proposal.md`。本 change 涉及的既有事实（均为本轮实证）：

- 战斗内已是单虚拟线程 actor：`BattleActorRuntime.start()` 由 `BattleSession.java:634` 传入
  `this::processBattleMessage`，`processBattleLogicLoop`（`BattleActorRuntime.java:152-182`）按
  `TICK_INTERVAL_MS=50` 驱动，`drainOneFrame`（`:105-130`）先排 command、再排 message、最后 tick。
  `BattleTickDispatcher.accept`（`:62-64`）与各 `*TickSystem` 全在 owner 线程。
- 战前状态机主路径**已经在 owner 线程**：连接线程经 `EnhancedBattleSessionManager.submitBattleMessage`
  → `BattleSession.submitMessage`（`:695-713`）投递 inbox → `BattleMessageRouter.route` → handler →
  `@BattleScope` service → 进程级单例方法同步执行。线程归属由调用链决定，不由对象持有者决定。
- 三条越界旁路：`BattleMessageService.handleCreateBattle`（`:77-86,128`）在 CS 连接线程、
  且 owner 线程已启动后直接写 `BattleInfo`；`BattleService.processBattleHeartbeat:374` 调用
  `EnhancedBattleSessionManager.onHeartbeat()`（`:511-521`）与 `endBattle()`（`:389-426`）在心跳线程直写；
  `BattleInfo.java` 全文零 volatile / 零锁 / 零并发容器（`playerInfos` 为普通 `HashMap`）。
- `scene-battle-heartbeat` 是 `BattleHeartbeatManager.java:46-49` 起的独立 1s 调度线程，业务逻辑仍要经
  `:385` 的 `submitCommand` 投回 owner 线程。归档 `2026-11-01-audit-battle-thread-ownership/design.md:125`
  已明确写下「心跳应改为 battle 线程自带定时器」但未落地。
- 战斗内 DI 为 Dagger 2.51.1（root `pom.xml:26-28,58-73`、`scene-server/pom.xml:120-175`），
  `BattleRootComponent.java:13-14` 为 `@Singleton` 根组件，`SpringBridgeModule.java:177-310` 把十余个
  Spring 单例桥接进图；`BattleSessionRuntimeFactory.java:90-152` 的 12 个 setter 是为绕构造器循环。
- `NavMapManager.java:22-24` 用 `ConcurrentHashMap` + `newKeySet()`，`getNavMap:27-29` 懒加载；
  `GridNavMap.java:21-38` 字段全为 `private final` 且构造后只读。
  `BattlePathCacheService.java:26,87,91,105` 是运行时 LRU（`NavigationService.java:79,90` 读写）。

### C++ 线程模型对照（只读外部源，绝对路径）

| C++ 原件 | 职责 | Java 映射 |
|---|---|---|
| `main.cpp:17-39` + `SSWorkThreadMgr.cpp:281-295` `Update()` 的 `while(true)` | 网络 IO、`CheckDelBattleCallbackQueue()`、`m_BattleTimer.Run()`、`Sleep(1)` | 进程全局 actor 线程（IO 拆帧已由每连接线程承担，故只保留路由表、建战/销毁、回调清理与消息分发） |
| `Start()` 建 N 个 `BattleLogicThreadActor`（按 CPU 核数），每 actor 一个 `Active` + 自己的 `CSSBattleMgr`，battle→actor 由 `m_BattleID2ActorIDMap` 固定绑定（`BattleLogicThreadActor.cpp:19-32`） | 承载多场战斗、一场战斗永远落在同一线程 | 每场战斗一条虚拟线程（粒度比 C++ 更细，单 owner + command 队列不变量一致） |
| `BattleLogicThreadActor.cpp:14-16` 在 actor 构造时注册 100ms `CSSBattleMgr::OnBattleHeartBeat` 定时器，由 `Active::RunWithUpdate()` 内 `m_ThreadTimer.Run()` 驱动 | 选人/符文/加载超时、阶段切换、`SetBattleState()` 内联下发全在 actor 线程 | owner 线程自带 100ms 节拍（由 50ms tick 累计），无全局调度线程 |
| 网络线程只有 `Buffer`，`m_pActive->Send()`（`BattleLogicThreadActor.cpp:155/165`），拿不到 `CSSBattle` 指针 | 物理上无法越界写战斗状态 | 全局/连接线程只投递 command，不持有战斗状态引用 |
| `NotifyDelBattle` 只 push 一个 battleId 到 `concurrent_queue`，主线程 `CheckDelBattleCallbackQueue()` 清路由表（归档 `design.md:102-104`） | 终态在 actor 线程、注册表清理在主线程 | 战斗线程写终态 + 投递销毁回调 command 给全局线程清注册表（**双向 command**） |

## Goals / Non-Goals

**Goals:**

* 进程级状态有唯一 owner 线程，业务代码不再需要锁、`ConcurrentHashMap`、`volatile` 打补丁。
* 心跳/阶段推进内聚到 owner 线程，与 C++ actor 自带定时器一致。
* 缓存按数据性质归属，静态数据不可变、运行期缓存 per-battle。
* 进程级业务单例由编译期 DI 图持有，循环依赖与缺失依赖在构建期失败；Spring Boot 壳不持有业务 bean。
* 其余服务器采用同类模型，收敛各自独立调度线程。

**Non-Goals:**

* 不改变任何协议线格式、消息 ID、客户端可见回包内容（A8）。
* 不改变配置解析结果、回退顺序、告警文案（`scene-config-spring-beans` 已保留该 requirement）。
* 不把战前状态机搬进全局线程 —— 链路 A 已在 owner 线程，只收口越界旁路。
* 不改动 `battle/layer` 四层契约接口本身，不新增跨战斗全局反查入口。
* **不移除 Spring Boot 启动壳**：`@SpringBootApplication`、`application*.yml` / profile 配置加载、
  Spring Cloud Alibaba Nacos 服务发现封装、数据源等框架能力 SHALL 保留（用户决定复用其库简化开发）；
  本 change 只把**业务对象**移出 Spring 容器的管理范围。
* 不修改 `cpp_lastwar` / `unity_lastwar`（A9），不照抄 C++ 无调用点的死代码（A6）。

## Decisions

### D1 · 进程级线程模型与职责边界

采用「**进程全局虚拟线程 + 每 TCP 连接虚拟线程 + 每战斗虚拟线程**」。全局线程独占：
战斗表、`user↔battle` 映射、`guid↔(gsid,gcnid)` netinfo、gate 连接表、CS 建战与销毁、
入站消息到战斗 inbox 的路由。全局线程 SHALL NOT 持有战斗状态引用。

双向 command 边界（对应 C++ 的 `m_pActive->Send()` 与 `NotifyDelBattle` 回调队列）：

```
连接线程 --(投递)--> 全局线程 --(建战/加人/超时/结束 command)--> 战斗 owner 线程
战斗 owner 线程 --(销毁回调: battleId)--> 全局线程 --(清理注册表)
```

全局线程内部的命令队列是**唯一保留的并发结构**（跨线程投递通道）；
所有注册表容器退化为普通 `HashMap` / `HashSet`。

* 备选 A：保留现有 Spring 单例 + `ConcurrentHashMap`，只修三条越界路径。
  否决：并发容器与散落锁仍留在进程级，无法达成「与战斗内一致」的目标。
* 备选 B：全局线程也直接执行战前状态机。
  否决：链路 A 已在 owner 线程，搬过去会把全局线程变成所有战斗的单点瓶颈，且违背 C++ 用 N 个 actor 分摊的意图。

### D2 · 心跳内聚到 owner 线程

把 `processBattlePhaseTick`（`BattleService.java:395-407`）挂到 owner 线程的 tick 编排：
由 `BattleActorRuntime` 的 50ms 循环累计到 100ms 触发一次（对齐 C++ 节拍），
经 `BattleTickDispatcher` 新增一个 phase 分发入口在**同一线程内**执行，不再经 `submitCommand`。
`BattleHeartbeatManager`、`BattleService.processBattleHeartbeat`、
`EnhancedBattleSessionManager.onHeartbeat` / `checkTimeoutBattles` 删除。
`endBattle` 拆成两半：终态与战斗内状态写留在 owner 线程，注册表 `unregisterBattle` 走 D1 的销毁回调。

* 备选：保留 `scene-battle-heartbeat` 但只投递 command、不直写。
  否决：仍多一条独立线程、仍需遍历全部战斗、越界读仍在；归档审计 `design.md:125` 明确要求改为 battle 线程自带定时器。

### D3 · 缓存归属

两类数据分别处理：

| 数据 | 现状 | 改造 |
|---|---|---|
| 静态地图阻挡 / 网格（`GridNavMap`，字段全 `final`） | `NavMapManager` 的 `ConcurrentHashMap` + `newKeySet()`，`computeIfAbsent` 懒加载 | `MapFileNavMapLoader.listAvailableMapIds()` 枚举候选目录中的 `.map` 文件；`NavMapManager` 构造期（容器启动线程）一次性加载并发布 `NavMapSnapshot`（`InBattlePojo`，`Map.copyOf` 不可变映射），运行期只读、未命中返回兜底空地图，缺失告警只在启动期记录 |
| 运行期路径 LRU（`BattlePathCacheService`） | `@Service` 进程级单例，`ConcurrentHashMap` + 3 处 `synchronized` | `BattlePathCacheService` / `NavigationService` 去掉 `@Service`、标 `@BattleScope`，由 `BattleSessionRuntimeFactory.createRuntime` 在每场战斗装配期各 `new` 一份；`SpringBridgeModule` 移除进程级桥接；容器退化为普通 `HashMap` / `LinkedHashMap`，3 处 `synchronized` 删除 |

> 批次 4 实现口径：路径缓存按「每战斗装配期各 new 一份」落地，与 Dagger 子组件装配等价（同在每场战斗创建流程内），
> 未把两个类改为 `@Inject` 由 Dagger 直接构造，避免改动 `BattleAssembler` 的手动装配链；
> 地图加载放在 `NavMapManager` 构造器而非全局线程，二者同属进程启动期一次性行为。

* 备选 A：保留共享 + 并发容器。否决：与 D1 目标冲突。
* 备选 B：按 `(地图, 起点, 终点)` 预生成不可变路径表。
  否决：组合空间爆炸，且动态阻挡存在时路径本就不缓存，预生成无法覆盖。
* 代价：每场战斗各自缓存一份路径（内存换无锁隔离），战斗结束随图回收。

### D4 · 编译期 DI 接管业务对象，Spring Boot 仅作启动壳

按用户决定，**保留 Spring Boot 作为启动壳**，继续复用其配置加载（`application*.yml` / profile /
`@ConfigurationProperties`）、Spring Cloud Alibaba Nacos 服务发现封装、数据源等框架库以简化开发；
但**业务对象不再由 Spring 容器管理**：进程级业务单例由 Dagger 2.51.1 根组件构造并持有，
`SpringBridgeModule` 删除，`BattleRootComponent` 的 `@Singleton` 绑定直接提供配置管理器、
`GateServerManager`、`NavigationService` 等；战斗级实例仍走 `@BattleScope` 子组件。

壳与图的边界（本决策的核心）：

| 约束 | 内容 |
|---|---|
| 壳允许 | `SpringApplication.run`、`@SpringBootApplication`、启动壳配置类读 `@Value` / `@ConfigurationProperties`、持有 Spring Cloud Nacos 客户端与数据源、在明确时机调用图入口 init / shutdown |
| 壳禁止 | `@ComponentScan` 扫描业务包、`@Autowired` 业务类型、`getBeansOfType(...)` 反查、`ApplicationContextProvider.getBean`、以 `@Bean` 形式暴露业务对象、向图 Builder 传入 `ApplicationContext` |
| 壳 → 图 | 只在构造期一次性传入**配置值 + 外部客户端对象**（如 `NamingService` / `NacosServiceDiscovery` / `miniBattleObjNum`），之后不再交互 |
| 图 → 壳 | 无；图 SHALL NOT 反向取容器实例 |

> 批次 2 补充（用户裁定）：`SceneGlobalActorRuntime` 作为进程级运行时 `@Component` 由 Spring 注入
> `SceneNettyServer` 与 `EnhancedBattleSessionManager` 的同一实例，使 `endBattle` 的销毁回调
> 能投递到全局线程。它属基础设施运行时而非业务 bean，SHALL NOT 被当作「壳持有业务 bean」的先例；
> 批次 7 迁入编译期图时与其它进程级单例一并处理。

> 批次 6 补充（用户裁定「建机制不铺全量」）：`@MessageHandler` 约 80+ 个、6 个 `*DeserializerConfig`，
> 而 common 与其余模块当时均无 Dagger 依赖（8.1 才铺）。本批只在 common 引入 Dagger 依赖与 APT、
> 建 `MessageHandlerRegistry`（`ProcessDao`，构造期接收显式集合）并把 `MessageHandlerScanner` 的
> `ApplicationContext.getBeansOfType(...)` 反查去掉；`CommonHandlerModule` / `CommonHandlerComponent`
> 用 common 三个心跳 handler 的 `@IntoSet` 显式绑定作为模板与编译期门禁。
> 各模块 handler 与 6 个 `*DeserializerConfig` 的显式化（原 6.2）并入 8.2，随各模块加 Dagger 时按模板铺开。
> 过渡期 `MessageHandlerRegistry` 的构造集合由 Spring 按类型注入所有 `SimpleMessageHandler` bean
> （一处注入点，SHALL NOT 回到运行时反查）；批次 8 只需替换这一处来源即完成由图提供。

> 批次 7 补充（用户裁定「试点收窄」）：`SpringBridgeModule` 的 21 个进程级单例若由图直接构造，
> 会撞上 `EnhancedBattleSessionManager` 构造器依赖 `BattleSessionRuntimeFactory`、而工厂又构建根组件的
> 编译期循环；且 `SkillConfigManager` / `UnitConfigManager` 等带 `@Autowired` 构造器、并非无依赖。
> 本批改为 `ProcessSingletonSeed`（具名字段的显式集合，无 Spring 类型、无 setter 绕行）由
> `ProcessGraphEntry` 启动壳在 `@PostConstruct` 一次性经 `@BindsInstance` 传入根组件，
> `ProcessSingletonModule` 逐条 `@Provides @Singleton` 转发；`BattleSessionRuntimeFactory` 删掉
> 12 个 setter、`@Value` 与 bridge，只保留 `initialize(componentFactory, seed)` 一处接线，
> 循环因此被"图由壳构建"断开。`@Component` / `@Service` / `@Autowired` / `@Value` 的
> 85 个业务类清除与进程级单例改为由图直接构造，留到批次 8.2 随各模块迁移按同一模板铺开。

> 批次 8 补充（用户本轮点名「依赖迁移 与验证」）：本轮只做 8.1 + 8.4——root
> `maven-compiler-plugin` 的 `annotationProcessorPaths` 补 `dagger-compiler`（lombok 之后），
> 版本沿用既有 `dependencyManagement`，7 个模块各补 `dagger` / `javax.inject` /
> `dagger-compiler(provided)` 三个无版本依赖；`mvn clean install -DskipTests` 九模块编译通过、
> 六模块定向回归与 scene-server DI 门禁回归全绿。8.2 实测约 180+ 个业务类注解清除 + 显式集合 +
> 各服 `bootstrap/` 图入口 + `TcpSession*` 门禁，8.3 为 central 调度器收敛，两者与「依赖迁移」
> 不是同一工作块，顺延为后续子批；本轮不动业务类注解与调度器，SHALL NOT 声称批次 8 整体完成。
> D4 的「构建」落点表描述的「其余 8 个模块补依赖」即本批 8.1，已完成。

> 批次 8.2a 补充（用户裁定「反序列化器显式化」）：8.2 实测拆为四块（tasks 8.2a~8.2d），本轮只做
> 反序列化器链路。实证结论：`MessageDeserializerScanner` 的「传统方式」
> `getBeansOfType(MessageDeserializer.class)` 恒为空（全库三个 `MessageDeserializer` 实现均由代码
> 直接构造、无 Spring bean），声明式方式却用 `getBeansOfType(Object.class)` 扫全部 bean；
> `AutoMessageDeserializerFactory.sharedScanner` 被 `ServerSession` / `ClientSession` /
> `VirtualThreadNettyServer` 三处读取；`ClientSession` / `VirtualThreadPerClientHandler` /
> `SceneMessageDeserializerFactory` 全库零生产调用点；运行日志 `[CONFIG ERROR]` 零命中。
> 本轮把 7 个 `*DeserializerConfig` 收敛为 `DeserializerConfigSource` 显式集合，scanner 改为构造期
> 生成 `Map.copyOf` 不可变索引的 `ProcessDao`，删除静态 `sharedScanner` 与其两个工厂类，
> 注册表经 framework 构造期注入会话，`checkMissingDeserializers()` 改启动期抛 `IllegalStateException`，
> 「模块优先 + 全局回退」取用语义以 `getDeserializerWithModuleFallback` 保留。
> 保留 Spring 按类型注入 `Collection<DeserializerConfigSource>` 作为**一处过渡点**
> （与 D4「批次 8 只需替换这一处来源即完成由图提供」一致），换图并入 8.2b。
> 另一套 `MessageDeserializerFactory` / `MessageDeserializerRegistry` 静态 SPI 与 5 个模块
> `META-INF/services` 文件本轮未动，登记为 Workflow follow-up；`BATTLE_THREAD_OWNERSHIP_AUDIT.md`
> 的 `sharedScanner` 保留项同步删除（34 → 33 处）。

> 批次 8.2b-1 补充（用户裁定「只做去容器反查」）：实测 8.2b 可拆两块，本轮只做去反查。
> 实证结论：全库 5 个 `*NettyServer` 中只有 gate-server 覆写 `initializeHandlers()` 并真实反查容器
> （4 处 `applicationContext.getBean(...)` + 1 处 `getBeansWithAnnotation(GcForward.class)`），
> 其余 4 服的 `@Autowired ApplicationContext` 字段只有声明、零使用；gate 那 4 个 `getBean` 类与
> 2 个 `@GcForward` 转发器全都带 `@Component` + `@MessageHandler`，本来就在
> `MessageHandlerRegistry` 构造期显式集合里，gate 是绕开注册表的重复实现；6 个 handler 的
> `getName()` 互异，按 name 分组不会覆盖；唯一例外 `scene-server/CreateBattleHandler` 不带
> `@Component`（换图时需单独处理）。本轮 gate 改走
> `MessageHandlerScanner.registerHandlersForServerType(GATE_SERVER, framework)`，`@GcForward`
> 额外 msgId 映射从 `getHandlersForServerType` 显式集合过滤；5 个死字段、随之未使用的
> `@Autowired` import 与「GateServer 不走注解扫描」过时注释同步清理；
> `MessageHandlerRegistry` 保留一处 Spring 按类型注入过渡点（与 D4 一致），
> 72 个 `@MessageHandler` 的 `@IntoSet` 换图拆为 8.2b-2、顺延到 8.2c 建图之后，
> SHALL NOT 提前半截建图。

> 批次 8.2c-1 补充（用户启动「通用骨架实现」）：按 tasks 8.2c-1 落地 common 通用骨架。
> 新增 `common/actor/` 三件套：`ProcessGlobalCommand`（`ProcessPojo` 函数式接口）、
> `ProcessGlobalInbox`（`ProcessDao` 有界队列）、`ProcessGlobalActorRuntime`
> （`ProcessController` 基类：单虚拟线程 + 命令队列 + `submit` / `start` / `shutdown`）。
> tick 节拍以 `tickIntervalMillis` + `LongConsumer` 成对提供，按到下一次 tick 的剩余时间等待
> `inbox.poll`（命令到达立即唤醒），在 actor 线程内按间隔执行心跳；未提供时退化为固定 50ms
> 轮询的纯命令队列，与批次 1 的 `SceneGlobalActorRuntime` 行为逐字一致。该能力直接回应
> D7.3 判定 2「心跳语义逐服不同、SHALL 按服配节拍」，同时 SHALL NOT 引入 actor 池 /
> per-battle actor（判定 1）。`SceneGlobalActorRuntime` 改为继承基类、保留类名与 `@Component`
> （`SceneNettyServer` 生命周期回调、`EnhancedBattleSessionManager` 销毁回调、
> `ProcessGraphEntry` 引用点均不变），删除 scene 侧重复的 `SceneGlobalInbox` /
> `SceneGlobalCommand`，避免两套命令类型并存。新类按「声明即自动纳入」由
> `ProcessLayerContractTest` 扫描（4 项门禁实测通过），未手工登记、未在门禁里写死类名。

> 批次 8.2c-2 补充（用户要求「按模板搭建平衡服试点骨架」）：按 tasks 8.2c-2 落地 balance-server。
> 沿用批次 7「试点收窄」口径：只建骨架、不动现有业务类注解（`BalanceNettyServer` /
> `BalanceServerApplication` / 5 个 handler / `ServerManager` 零改动），业务类注解清除留 8.2d。
> 新增 `BalanceGlobalActorRuntime`（继承 8.2c-1 的 `ProcessGlobalActorRuntime`，无 tick，
> 对齐 D7.1「C++ BalanceServer 无独立 timer、单主线程 `while(true){ Update(); Sleep(1); }`」，
> 由图构造、不带 `@Component`）；按 scene 模板新增 `BalanceProcessSingletonSeed`
> （`ServerManager` + `ServiceDiscovery` 具名字段）/ `BalanceSingletonModule`
> （`@Provides @Singleton` 转发 + 提供全局 actor）/ `BalanceRootComponent`
> （`@Singleton @Component` + `@BindsInstance singletonSeed(...)`，暴露 `globalActor()` /
> `serverManager()`）；`BalanceProcessGraphEntry`（启动壳 `@Component`，`@PostConstruct`
> 建图并 `start()` 全局 actor、`@PreDestroy` `shutdown()`）。
> balance pom 未声明 lombok，seed 与 graph entry 用显式构造器代替模板的
> `@Getter @RequiredArgsConstructor`，避免引入新依赖；未改 pom。
> 图入口只传配置 / 外部客户端对象与现有进程级对象，SHALL NOT 向图传入 `ApplicationContext`、
> SHALL NOT 容器反查；TCP bind 与 Nacos `tcpReady=true` 注册仍由 `VirtualThreadNettyServer`
> 既有流程承担，本类不重复拉起。试点实证 Dagger APT 在新增模块可用，为 8.2c-3~7
> 与 8.2b-2 / 8.2d 提供可复制模板。

> 批次 8.2c-3 补充（用户要求「启动登录服试点骨架并裁定执行器归属」）：按 8.2c-2 模板落地 login-server。
> 骨架：`LoginGlobalActorRuntime`（继承 `ProcessGlobalActorRuntime`，无 tick，对齐 D7.1
> 「C++ LoginServer 单主线程 `while(true){ SdkConnector::Update(); Run(); Sleep(1); }` + 1 条
> SDK 异步 I/O 线程、无独立心跳 timer」）/ `LoginProcessSingletonSeed`（`SDKConfig` 配置值 +
> `ServiceDiscovery` 外部客户端 + `AuthService` 业务状态中心，显式构造器）/ `LoginSingletonModule` /
> `LoginRootComponent`（`@BindsInstance`，暴露 `globalActor` / `authService`）/
> `LoginProcessGraphEntry`（`@PostConstruct` 建图启停 actor）。沿用批次 7 seed 过渡态与
> 8.2c-2 的「只建骨架、不动业务类注解」，login pom 未动。
> **执行器归属裁定（用户拍板「保留为纯 I/O 回调」）**：`login-sdk`（`SDKConnector`）与
> `login-bsaddr`（`LoginMessageHandler`）都 SHALL NOT 收进全局线程。依据：
> ① C++ LoginServer 原型是单主线程 + 1 条 `boost::thread` 跑 `io_service.run()`，SDK 结果经
> `m_SDKCallbackQueue` 回主流程，I/O 线程本就独立于主循环（D7.1）；
> ② `login-bsaddr` 下发 BS 地址需等 Nacos `tcpReady=true` 最长 60s，塞进单线程全局 actor
> 会停摆整服主循环，与 D7.3 判定 1/2 相悖；
> ③ D7.3 判定 3 的「收敛」对象是各服自造的**业务调度器**（如 central `MatchmakingService`），
> 不是对齐 C++ 的 I/O 线程。
> 两者 SHALL 只做纯 I/O 回调、SHALL NOT 持有业务状态（`AuthService` 用户态仍由每连接 handler
> 在主流程访问）；全局 actor SHALL NOT 承接 SDK / BS 地址 I/O，图入口 SHALL NOT 持有
> `ExecutorService` / `SDKConnector`。本轮两个 executor 代码零改动，边界由
> `LoginProcessGraphEntry` Javadoc 与 `LoginProcessGraphSmokeTest` 静态断言锁定。
> **【死代码 follow-up】** `SDKConnector` 全库零生产调用点（仅自身文件内引用），本轮不删不接，
> 登记到 tasks Workflow follow-up，需另开 change 处理。

> 批次 8.2c-4 补充（用户要求「启动机器人客户端试点并裁定执行器归属」）：按 8.2c-2 模板落地
> robot-client，且是首个启用 8.2c-1 tick 能力的服。骨架：`RobotGlobalActorRuntime`
> （继承 `ProcessGlobalActorRuntime`，配 50ms tick 节拍 + 轻量计数探针；以
> `this(new AtomicLong())` 委托构造避免在 `super(...)` 参数里引用 `this`）/
> `RobotProcessSingletonSeed`（`RobotClientProperties` + `NacosServiceWatcher` +
> `RobotClientManager` 具名字段）/ `RobotSingletonModule` / `RobotRootComponent`
> （`@BindsInstance`，暴露 `globalActor` / `robotClientManager`）/
> `RobotProcessGraphEntry`（`@PostConstruct` 建图启停，客户端禁用时跳过）。沿用批次 7
> seed 过渡态与 8.2c-2 的「只建骨架、不动业务类注解」，robot pom 未动。
> **执行器归属裁定（用户拍板「裁定收敛、本轮只建带 tick 骨架」）**：实证 C++ Robot 是单主线程
> `while(true){ pNetMgr->Update(); gRobotMgr->Update(curTime, delta); Sleep(1); }`，
> `CRobotMgr::Update` 遍历每个 robot 的 `OnHeartBeat`，**无任何独立线程**（D7.1）。Java 三类
> 执行器（`robot-client-scheduler` 的 30/60/30s 定时、`robot-client` 的异步重连、每机器人
> `asyncExecutor` 的 5s `Thread.sleep` 心跳循环）都是该主循环的分散版，按 D7.3 判定 3
> SHALL 收敛为全局 actor 的 tick 驱动（去掉 sleep 循环、定时任务改按时间判断触发），
> 对齐 C++ `OnHeartBeat(curTime)` 语义；但长期 `Thread.sleep` 循环 SHALL NOT 直接塞进
> 单线程命令队列（会停摆整条线程）。
> 本轮按「试点收窄」只建带 50ms tick 的骨架，tick 探针仅计数、SHALL NOT 接管任何 executor、
> SHALL NOT 持有业务状态；三类执行器代码零改动，收敛改写登记为 Workflow follow-up 顺延后续
> 子批。边界由 `RobotProcessGraphEntry` Javadoc 与 `RobotProcessGraphSmokeTest` 静态断言
> 锁定（图入口 SHALL NOT 持有 `ExecutorService`；三个原字段仍各自存在）。

> 批次 8.2c-5 补充（用户要求「启动网关试点并裁定线程归属」）：按 8.2c-2 模板落地 gate-server。
> 骨架：`GateGlobalActorRuntime`（继承 `ProcessGlobalActorRuntime`，配 **100ms** tick 节拍 +
> 轻量计数探针，对齐 C++ GateServer `tHeartPack = 100` 的全局 `OnHeartBeat`）/
> `GateProcessSingletonSeed`（`ServerConnectionManager` + `GateServerConnector` 具名字段，
> `@Qualifier(GateConnectionManagerConfig.BEAN_NAME)` 显式构造器）/ `GateSingletonModule` /
> `GateRootComponent`（`@BindsInstance`，暴露 `globalActor` / `serverConnectionManager`）/
> `GateProcessGraphEntry`（`@PostConstruct` 建图启停）。沿用批次 7 seed 过渡态与 8.2c-2
> 的「只建骨架、不动业务类注解」，gate pom 未动。
> **线程归属裁定（用户拍板「保留基础设施线程 + 新增 100ms tick 骨架」）**：实证 C++ GateServer
> 是单主线程 `CGSKernel::MainLoop()`，每 100ms 触发全局 `OnHeartBeat`
> （CheckCSConnect / CheckSSConnect / ChechUserToken / ReportGsInfo），每循环
> `GSNetSessionMgr::Update()` + `Sleep(1)`；`GSKernel_UIThread.cpp` 全是注释掉的死代码、
> `GSConsole` 是独立进程，Java 侧无对应项（D7.1）。Java gate **自身零 `VirtualExecutors` /
> 定时器**，线程都在 common 基础设施：Netty boss/worker、每连接 `ServerSession` 虚拟线程、
> `ServerConnectionManager` 的 30s `server-conn-scheduler` 与共享 `EventLoopGroup`、
> `GateServerConnector`（`NacosAwareConnector`）；`InMemoryGateTokenService` 是静态
> `ConcurrentHashMap`、无定时线程。
> 裁定：上述网络 / 连接基础设施线程对齐 C++ 的网络线程与主线程分工，
> SHALL NOT 收进全局 actor 的单线程命令队列（连接 I/O 与阻塞等待会停摆整条线程）；
> 全局 actor 的 100ms tick 是**新增的主循环心跳**，不替代它们。
> 这是**全局**心跳节拍，SHALL NOT 与 scene 的每战斗 100ms 或 robot 的 50ms 混淆
> （D7.3 判定 2「按服配节拍」的逐服实证）。
> 本轮按「试点收窄」只建带 100ms tick 的骨架，tick 探针仅计数、SHALL NOT 接管任何
> 基础设施线程、SHALL NOT 持有业务状态，现有线程代码零改动；四项 `OnHeartBeat`
> 语义收敛登记为 Workflow follow-up 顺延后续子批。边界由 `GateProcessGraphEntry`
> Javadoc 与 `GateProcessGraphSmokeTest` 静态断言锁定（图入口 SHALL NOT 持有
> `ExecutorService` / `EventLoopGroup`；`ServerConnectionManager.scheduler` 仍存在、
> `GateNettyServer` 仍继承 `VirtualThreadNettyServer`）。

> 批次 8.2c-6 前置实测与裁定补充（用户要求「先裁定三项偏差再拆分任务」）：
> 全库实测 central-server 6 个 `VirtualExecutors`（`MatchmakingService` 的
> `central-matchmaking` 两个定时、`BattleManager` 的 `central-battle-manager`、
> `GuildManager` 5 处 / `InventoryManager` 1 处 / `QuestManager` 2 处短异步、
> `AsyncPersistenceManager` 的 10 条长期消费循环），对照 C++ `CCSKernel::MainLoop()`
> 单主线程 + `m_BattleTimer.Run()`：C++ 把 `CCSMatchMgr::Update`
> （`c_matcherDelay = 100`，`CSUserDBDataStruct.h:604`）、每用户
> `CCSUser::CheckDbSaveTimer`、`ProfileReport`（5000ms）全部注册在**主线程 timer**，
> 无任何独立线程（`CSKernel_MainThread.cpp:40-70`、`CSBattleMgr.cpp:34`、
> `CSUserMgr.cpp:157`、`CSKernel.cpp:185`）。
> **三项偏差裁定（用户逐项拍板推荐项）**：
> ① 节拍偏差：C++ 100ms vs Java 1000ms + 2000ms `processMatching` —— 收敛只把调度
> 来源换成全局 actor tick，**保持现有触发间隔语义不变**；10 倍偏差属 C++ 语义修正、
> 牵动 `match-ai-fill-wait` 时序，另开 change 对抗验证，SHALL NOT 在本 change 内对齐。
> ② `AsyncPersistenceManager` 10 条 `while(running)` 消费循环 + JDBC 阻塞 I/O ——
> **保留为独立 I/O 消费者、代码零改动、收敛范围外**（同 login `login-sdk` 裁定：
> 长期阻塞循环塞进单线程命令队列会停摆整条线程）；与 C++ 每用户 `CheckDbSaveTimer`
> 是否等价需对抗验证。8.3 验收口径据此收紧为「无残留独立**业务调度器**持有本服状态」。
> ③ `BattleManager.asyncGuardTask` / `ASYNC_GUARD_INTERVAL_MILLIS` 死字段 ——
> 登记 follow-up、本轮不删、另开 change 清理，避免 DI 迁移批次混入无关改动。
> **任务拆分（用户拍板「按层拆 3 子批 + 8.3 归并」）**：8.2c-6a 按模板建 central
> 骨架（bootstrap 图入口 + Dagger 根组件 + 一条全局 actor，调度器代码零改动）；
> 8.2c-6b（与 8.3 合并）定时调度器收敛（`MatchmakingService` 2 个 + `BattleManager`
> 1 个进 tick 按时间判断，保持 1000 / 2000 / 60000ms 语义），13 个测试类 / 49 个
> @Test 回归；8.2c-6c（与 8.3 合并）短异步收敛（Guild / Inventory / Quest 8 处）
> 进命令队列。8.3 标为「由 6b/6c 承载、同步勾选」不再单列收敛工作。三项偏差与
> 既有 follow-up 一并登记到 tasks.md Workflow follow-up。

> 批次 8.2c-6a 补充（用户要求「按模板建 8.2c-6a 中枢骨架」）：按 8.2c-2 模板落地
> central-server。骨架：`CentralGlobalActorRuntime`（继承 `ProcessGlobalActorRuntime`，
> 配 **50ms 基线 tick** 作主循环驱动时钟 + 轻量计数探针；Javadoc 明确 SHALL NOT 与
> C++ `c_matcherDelay = 100` 的匹配节拍混淆、SHALL NOT 据此把 `matchMgr.update()`
> 从 1000ms 改成 100ms —— 裁定①）/ `CentralProcessSingletonSeed`
> （`CentralServerConfig` 配置值 + `@Qualifier("centralConnectionManager")` 的
> `ServerConnectionManager` 外部连接对象 + `MatchmakingService` / `BattleManager`
> 业务状态中心，4 个具名字段、显式构造器）/ `CentralSingletonModule` /
> `CentralRootComponent`（`@BindsInstance`，暴露 `globalActor` / `matchmakingService`）
> / `CentralProcessGraphEntry`（`@PostConstruct` 建图启停）。沿用批次 7 seed 过渡态与
> 8.2c-2 的「只建骨架、不动业务类注解」，central pom 未动。
> 本子批按批次 8.2c-6 三项裁定锁定边界：**6 个调度器代码零改动**
> （`MatchmakingService` 2 个定时、`BattleManager` 清理定时、
> `GuildManager` / `InventoryManager` / `QuestManager` 短异步、
> `AsyncPersistenceManager` 10 条消费循环）；裁定②的持久化消费者保留为独立 I/O、
> 裁定③的 `BattleManager` 死字段不删，均由 `CentralProcessGraphSmokeTest` 静态断言
> 锁定（图入口 SHALL NOT 持有 `ExecutorService` / `ScheduledExecutorService`；
> 6 个调度器字段与死字段仍各自存在）。50ms 只是驱动时钟，各业务定时任务的触发间隔
> 由 8.2c-6b 按裁定①保持现有 1000 / 2000 / 60000ms 语义单独判断。
> 回归：`CentralProcessGraphSmokeTest` 5 tests、`cpp-match-mgr` / `match-ai-fill-wait`
> 基线关键用例 12 tests、全量 `mvn test` 九模块均全绿。

> 批次 8.2c-6b 补充（用户要求「启动 8.2c-6b 调度器 收敛 49 项 回归 测试」）：
> 把 3 个定时调度器从独立 `ScheduledExecutorService` 收进全局 actor 的 tick 驱动。
> `CentralGlobalActorRuntime` 扩展为定时注册表：私有静态 `TickState` 承载
> `tickAction`（`state::onTick` 方法引用，避免 `super(...)` 参数引用 `this`），
> `CopyOnWriteArrayList<PeriodicTask>` 存任务，`onTick(now)` 按
> `now >= nextTriggerAt` 触发、`nextTriggerAt` 初值 0 对齐 `initialDelay=0`、
> 触发后 `nextTriggerAt = now + interval`，单任务异常独立 try/catch 不终止主循环；
> 保留 8.2c-6a 的 `getTickCount()` 探针并新增 `getPeriodicTaskCount()`。
> `CentralProcessGraphEntry.initializeGraph()` 在 `start()` 前注册
> `processMatching`(2000ms) / `updateMatchMgr`(1000ms) / `cleanupExpiredBattles`(60000ms)，
> 三个间隔值以 `MATCHING_INTERVAL_MILLIS` 等常量锁定并写进静态断言。
> `MatchmakingService` 删 `scheduler` / `matchingTask` / 两个 `scheduleAtFixedRate` /
> `@PreDestroy destroy()`，`@PostConstruct init()` 只保留 `matchMgr.setMatchedHandler(this)`，
> 新增 `public updateMatchMgr()` 暴露 `matchMgr.update()`（唯一生产入口）；
> `BattleManager` 删 `scheduler` / `cleanupTask` / `@PostConstruct init()`，
> `@PreDestroy destroy()` 保留业务清理遍历与裁定③死字段 `asyncGuardTask.cancel`。
> 三个业务方法体（`processMatching` / `cleanupExpiredBattles` / 清理遍历）零改动，
> 实测 13 个测试类 / 49 个 @Test 全绿（另新增 5 + 更新 5 个定向测试，共 59）。
>
> **裁定落地**：①间隔值保持 1000 / 2000 / 60000ms 不变，SHALL NOT 对齐 C++ 100ms
> （10 倍偏差另开 change，见 Workflow follow-up）；②`AsyncPersistenceManager` 的
> 10 条消费循环保留为独立 I/O 消费者、不进收敛范围；③`BattleManager` 死字段不删。
> 50ms 驱动时钟会量化定时触发（误差 ≤ 50ms，对远大于 50ms 的三个间隔无语义影响）；
> 原 `scheduleWithFixedDelay` 的「执行完成后再计时」改为固定速率 `now + interval`，
> 属 DI 迁移可接受范围，节拍值不变。8.3 归并到 8.2c-6b/6c 同步勾选，本批只完成 6b，
> 故 8.3 保持未勾选、待 6c 完成后再同步勾选。

> 批次 8.2c-6c 补充（用户要求「启动 8.2c-6c 短异步收敛」）：
> 实测修正 tasks 措辞——8 处全是 `CompletableFuture.supplyAsync(..., executorService)`
> （返回 `CompletableFuture<T>`），全库 `runAsync` 零匹配；`GuildHandler` 4 处
> `.thenAccept(...)` 依赖返回契约，另 4 个方法全库零生产调用点。因此按用户裁定
> 「Executor 桥接」收敛，SHALL NOT 改成 `submit()` 丢弃返回值、SHALL NOT 改 8 个方法签名。
> 新增 `CentralActorExecutor`（`implements Executor, ProcessService`）：构造参数
> `Consumer<Runnable>` 窄依赖，`execute` 把 `CompletableFuture.AsyncSupply` 委托给
> 图入口传入的 `command -> globalActor.submit(command::run)`；只依赖窄回调，
> SHALL NOT 反向引用 `ProcessGlobalActorRuntime`（`ProcessController`）等上层契约实现类，
> 使依赖单向检查在任何模块门禁下都成立。
> 三个 Manager 删独立 `newVirtualPerTaskExecutor` 与 `@PreDestroy shutdownExecutor()`，
> 改 `private Executor actorExecutor = Runnable::run` 默认同步串行（脱离启动壳仍可用，
> 对齐 C++ 主线程语义）+ `public setActorExecutor(...)`；8 处仅换 executor 参数，
> 方法体 / 签名 / Future 契约 / `GuildHandler` 调用方零改动。
> `CentralProcessGraphEntry` 构造器加三个 Manager，注入 SHALL 在 `globalActor.start()`
> 之前完成。验收：central-server 全模块 145 tests 全绿（含 6b 的 49 项回归基线）；
> 全库三个独立线程池名零残留，central 仅剩裁定②范围外的 `AsyncPersistenceManager`
> 1 处 `VirtualExecutors`；8.2c-6 父项与 8.3 随三个子批完成同步勾选。

> 批次 8.2c-7 补充（用户要求「启动 8.2c-7 场景服务骨架对齐」）：
> **实测先行**：`SceneGlobalActorRuntime` 已在 8.2c-1 完成「改用 common 基类」
> （`extends ProcessGlobalActorRuntime`、无 tick、每战斗 100ms 心跳保留），
> tasks 原文的这部分已落地；真正未对齐的是**全局执行体的所有权**——scene 仍是
> `@Component` Spring bean，由 `SceneNettyServer` 的 `@PostConstruct`/`@PreDestroy`
> 启停、`EnhancedBattleSessionManager` 用 `@Autowired(required=false)` 持有、
> `ProcessGraphEntry` 注入只为打日志，而其余 5 服均为「图 provider `new` → 根组件
> `globalActor()` → 图入口 `@PostConstruct` start / `@PreDestroy` shutdown」。
> 用户据此裁定「完整对齐」。闭合前梳理出的 4 个启动断点：① 图入口 `final` 构造注入
> 已非 bean 的 `SceneGlobalActorRuntime` → `NoSuchBeanDefinitionException`；
> ② `SceneNettyServer` `@Autowired(required=true)` 同样失败；③ 图入口无 `shutdownGraph()`
> → 全局 actor 永不停止；④ Manager `@Autowired(required=false)` 恒 null →
> `submitBattleUnregister` 退回就地清注册表（越界写，违反 D1 门禁）。
>
> 落地：`SceneGlobalActorRuntime` 去 `@Component`；`ProcessSingletonModule` 加
> `@Provides @Singleton provideGlobalActor()`（无参 `new`，不依赖 seed）、
> `BattleRootComponent` 暴露 `globalActor()`；`ProcessGraphEntry` 的 `globalActor`
> 改非 final，`@PostConstruct` 依序「建根组件 → `battleComponentFactory()` →
> `runtimeFactory.initialize` → `component.globalActor()` → `setGlobalActor` 显式接线
> → `start()`」（延迟 start，晚于所有接线），新增 `@PreDestroy shutdownGraph()`；
> `SceneNettyServer` 删字段 / 两个生命周期方法 / 两个 import；`EnhancedBattleSessionManager`
> 改 `public setGlobalActor(...)`，销毁回调命令投递链不变。全库 `@Autowired`/`@Component`
> 修饰 `SceneGlobalActorRuntime` 零残留，4 个断点闭合。
>
> **D7.3 判定 4 仍是有意差异**：C++ 为 N 个 actor 线程承载多场战斗，Java 为每场战斗
> 一个 `BattleActorRuntime` 虚拟线程；本批只对齐「进程全局执行体」骨架，
> SHALL NOT 改动 `BattleActorRuntime` 的 50ms tick / 100ms 心跳，SHALL NOT 记为「已完整对齐」。
> 验证：`SceneProcessGraphAlignmentTest` 6 tests、`SceneGlobalActorRuntimeTest` 4 +
> `ProcessLayerContractTest` 4 + Dagger 图相关定向共 16 tests、scene-server 全量
> 1114 tests、九模块全量编译与 `mvn test` 均 BUILD SUCCESS。

> 批次 8.2c-8a 补充（用户要求「推进 8.2c-8 编排并同步勾选」）：
> **实测先行，发现 tasks 依赖描述缺口**：原文写「依赖 8.2c-2~7 全部完成」，
> 但 `@ComponentScan` 收窄到启动壳配置包会让 5 个 `*ProcessGraphEntry`（各服包内
> `@Component`）、其构造注入的 38 类业务 bean、以及各模块合计 264 处组件注解
> （common 44 / scene 88 / central 65 / robot 29 / login 14 / gate 13 / balance 11）
> 全部不再注册，Spring 启动必然失败。真正的硬前置是 **8.2d**（约 180+ 业务类注解
> 清除、改由图构造）；`ServerDependencyGraph.getStartupOrder()` 改造前**全库零使用**
> （只有 `ServerHealthChecker` 用 `getDependencies`）；9.2 冒烟需真实拉起 Nacos 与五个端口。
> 故按用户裁定「拆子批、只做编排顺序落地」，把 8.2c-8 拆为 8a / 8b、9.1 拆为 9.1a / 9.1b。
>
> 8.2c-8a 落地：保留 `@ComponentScan` 现状（SHALL NOT 收窄）、保留 Spring Boot 启动壳 /
> `@Import` / `@Bean` / `DataSourceConfig`；改 `AllInOneStartupListener` 构造器注入
> `ServerDependencyGraph` + `ServerStateManager`，按 `getStartupOrder()` 拓扑序校验
> 5 个核心服务器：顺序覆盖全部 `ServerType`、依赖服先就绪、bean 已注册；任一项不满足
> 抛 `IllegalStateException` 显式失败，替换原「只校验 3 服 + `getBean` 失败仅 warn
> 静默降级」。就绪判据用 `getServerBean(type)` 非空——`isServerReady()` 依赖尚未被
> 驱动的状态机（初值恒 UNINITIALIZED），SHALL NOT 作为本校验判据。
> 新增 `AllInOneStartupListenerTest` 5 tests（拓扑序覆盖 / 五服全就绪 / 顺序不完整 /
> 依赖未先就绪 / bean 缺失显式失败）。
>
> **验收口径如实收窄**：`all-in-one/pom.xml` surefire 硬编码 `<skipTests>true</skipTests>`，
> 实测三种覆盖方式（`-DskipTests=false -P '!skip-tests-fully'`、`-Dsurefire.skipTests=false`、
> 仅 `-Dtest`）均输出 `Tests are skipped.`；定向测试源码已 testCompile 通过但**默认不执行**，
> SHALL NOT 声称全量测试覆盖。本轮回归以 `mvn -pl all-in-one -am clean compile
> -DskipTests` + 静态核对（`getStartupOrder()` 已接入、零 warn 降级、3 处显式失败、
> `@ComponentScan` 8 个业务包未改）+ 全量 `mvn test` 九模块 BUILD SUCCESS 兜底，
> 该事实显式登记 Workflow follow-up。8.2c-8b / 9.1b（收窄扫描 + 显式构造五图入口 +
> Grep 核对无业务包扫入 + 冒烟）与 9.2 / 9.3 保持未勾选，硬依赖 8.2d。

必须重新落点的能力（换 DI 不只是换注解）：

| 能力 | 现状 | 迁移落点 |
|---|---|---|
| 消息处理器注册 | `MessageHandlerScanner.java:26-27,57` 用 `@Autowired ApplicationContext` + `getBeansOfType(SimpleMessageHandler.class)` | 各服 Dagger `Module` 以 `@IntoMap` / `@IntoSet` 显式集合提供，由图入口注册到 `MessageHandlerManager`；归属歧义仍报错（A5） |
| 反序列化器 | `*DeserializerConfig` + `checkMissingDeserializers()` | 同一显式集合，缺失项启动期报 `[CONFIG ERROR]` |
| 生命周期 | `@PostConstruct` / `@PreDestroy`（如 `BattleHeartbeatManager.java:45,52`） | **启动壳仍可用** `@PostConstruct` / `@PreDestroy` 调用图入口 init / shutdown；业务类内部 SHALL NOT 出现这些注解 |
| 配置值 | `@Value`（`BattleSessionRuntimeFactory.java:59`）、`application*.yml` / profile | 由启动壳配置类读取并转成普通配置对象，构造期传入图 Builder / `BattleSeed`；业务类 SHALL NOT 读容器 |
| Nacos / Netty | `NacosAwareConnector`、`VirtualThreadNettyServer.registerToNacos()`、Spring Cloud Alibaba Nacos 封装 | **保留** Spring Cloud 的 Nacos 客户端作为壳持有的普通对象注入图；注册时序仍为「TCP bind 成功 → 注册并携带 `tcpReady=true`」，由壳协调；缺依赖仍显式失败（A4），SHALL NOT 加静态 host/port 兜底或静默降级 |
| all-in-one | `AllInOneApplication.java:41,51,63-87` 的 `@ComponentScan` / `@Import` / 5 个 `@Bean` + `orchestration/*` | 保留 Spring Boot 壳与 `@Import` / `@Bean`（用于图入口 / 编排器），`@ComponentScan` 收窄到启动壳配置包、不扫业务包；`ServerDependencyGraph` 顺序编排保留 |
| 构建 | Dagger 依赖与 APT 目前只在 root / `scene-server` | 其余 8 个模块补 `dagger` / `dagger-compiler` / `javax.inject`，保持 lombok 先于 dagger-compiler（root `pom.xml:58-59`、`scene-server/pom.xml:161-175` 的顺序约束） |

本决策**取代**上一版「Spring 完全退出」的假设；上一版已要求「若保留启动壳须先修订 D4 与相应批次」，
本轮按该要求完成修订（design / proposal / delta spec / tasks 同步）。
SHALL NOT 静默保留双轨入口：壳里若出现任何业务 bean，评审判违规。

**必须同步修订的规则文本**（否则评审判违规，见 Compliance 第 9 项）：
`openspec/architecture-principles.md` A2、`.codebuddy/rules/禁止手写进程级单例.md`、
`openspec/config.yaml` 的 `context` 与 `rules.design`、`openspec/specs/` 下相关 spec（本 change 的
delta 已覆盖）、`.codebuddy/workflows/change-review.js` 的 `architecture-principles` 维度、
`.codebuddy/agents/architecture-reviewer.md` 检查表第 9 项。
修订口径为「业务单例由图持有、Spring Boot 壳不持有业务 bean」，**不再**整体禁用
`@Value` / `@PostConstruct` / `@PreDestroy` 等启动壳能力。

### D5 · 越界旁路收口顺序

1. 建战：采用**延迟 start**（用户裁定）—— `createBattleWithId` 调工厂新增的 `createRuntime`
   （装配但不启动），`BattleMessageService.handleCreateBattle` 在 owner 线程启动之前完成
   deadline / 状态初始化与 `addPlayerToBattle`，随后显式调 `startBattle(battleId)`；
   `BattleBaseInfo` 延后到 start 之后下发，避免客户端回包在启动前被 inbox 拒收。
   工厂的 `createStartedRuntime` 仍保留启动语义供工厂测试与非建战路径使用。
   全部写入靠 `Thread.start()` 的发布边保证可见性，`BattleInfo` 保持普通 `HashMap`。
   采用延迟 start 而非「把写入搬进 `createBattleWithId`」的原因：
   `BattleMessageServicePhaseDeadlineTest` 直接 mock `createBattleWithId` 后断言
   `handleCreateBattle` 写入的 deadline，把写入搬进 mgr 会让该 mock 测试失去意义。
2. 心跳/超时：按 D2 删除调度线程；`checkTimeoutBattles` 改由 owner 线程节拍自查。
3. 结束：`endBattle` 拆分（终态在 owner 线程、注册表清理走销毁回调）。
4. 外部入口（离线、快速结束、GS 脚本）已有的 `submitCommand` 保持；`handlePlayerDisconnect` 的
   `session == null` fallback 直写改为丢弃或投递到全局线程，SHALL NOT 保留就地写。

### D6 · 战斗内冗余锁清理

实证结论：受击记录的 5 处 `synchronized`（`BattleUnitBehaviorService.java:60,73,450,479,507`）
与 `BattleHurtRuleService.java:46` 的 DCL，读写点全部由 owner 线程的 message drain / tick 发起，
无任何 inbox 之外的入口。删除这些锁并连带删除 `GameUnit.java:390` 的 `hurtRecordLock` 字段。
`EnhancedBattleSessionManager.ensureGuideBattleEventRule` 等（`:111-138`）全库 main 中无生产调用点，
属死代码，SHALL NOT 保留为「将来可能跨线程」的借口；若将来接上 GS 脚本消息，应走 command 而非 DCL。

### D7 · 其余服务器推广

各服按「Spring Boot 启动壳 + 一条全局线程 + 每连接一条线程」重建；壳继续提供配置与 Nacos 集成，
业务对象由本服编译期图管理；`central-server` 的
`MatchmakingService`（`newVirtualScheduledExecutor("central-matchmaking")`）等独立调度器收敛进全局线程。
各服 C++ 原件的线程模型 SHALL 在批次 8 开工前逐个复核（SceneServer 为 N+1，其余未必同构），
SHALL NOT 假定与 SceneServer 完全相同。

> 批次 8.2c 前置复核（用户要求「先复核各服线程模型」）：按 D7「开工前逐个复核」要求，
> 已以只读方式复核 `C:/lastWar/Server_2015021/cpp_lastwar` 六个服的入口与线程创建全集
> （排除 `CommonCPlus` / `ThirdFunc` 第三方）。下列 C++ 路径与行号均相对该根，
> 结论 SHALL 作为 8.2c 建各服图入口与全局线程的依据，SHALL NOT 假定各服与 SceneServer 同构。

#### D7.1 · 逐服 C++ 线程模型（实证）

| 服 | 入口主循环 | 业务线程 | 心跳节拍 | 关键事实 |
|---|---|---|---|---|
| SceneServer | `SSBattleMgr/main.cpp:17-35` → `CSSWorkThreadMgr::Update()` `while(true){ INetSessionMgr::Update(); CheckDelBattleCallbackQueue(); m_BattleTimer.Run(); Sleep(1); }`（`SSWorkThreadMgr.cpp:281-295`） | **N+1**：`Start()` 按 CPU 核数创建 N 个 `BattleLogicThreadActor`（`SSWorkThreadMgr.cpp:92-110`），每 actor 一条 `boost::thread`（`ELogging/ELogging/SSActive.cpp:185-198`） | **每战斗 100ms** `OnBattleHeartBeat`（`BattleLogicThreadActor.cpp:11-16`） | 一场战斗按 `GetMiniLoadActor()` 最小负载固定归属一个 actor、一个 actor 承载多场战斗（`BattleLogicThreadActor.cpp:19-32`）；配置 `ThreadNum` 读入 `m_ThreadNum`（`SSWorkThreadMgr.cpp:78`）但 `Start()` 未使用，属死配置 |
| CentralServer | `CSBattleMgr/main.cpp:14-36` → `CCSKernel::MainLoop()` `while(true){ kbhit; INetSessionMgr::Update(); OnHeartBeatImmediately(); m_BattleTimer.Run(); Sleep(1); }`（`CSKernel_MainThread.cpp:17-71`） | **单主线程**；`Start()` 只注册消息 handler、不起线程（`CSKernel.cpp:190-202`） | 每 tick `OnHeartBeatImmediately()` + `m_BattleTimer.Run()` | `async.cpp` 为 vendored Redis 库，非业务线程 |
| GateServer | `GSKernel/main.cpp:14-54` → `CGSKernel::Start()` → `MainLoop()`（`GSKernel.cpp:123-140`） | **单主线程**；`Start()` 只建 listener/connector | **全局 100ms** `OnHeartBeat`（`GSKernel_MainThread.cpp:12-47`） | `GSKernel_UIThread.cpp` 全为注释掉的旧代码、无 UI 线程；`GSConsole/main.cpp:13` 是独立进程，非 GSKernel 内线程 |
| LoginServer | `LoginServer/LoginServer.cpp:17-52` `while(true){ kbhit; SdkConnector::Update(); Run()→INetSessionMgr::Update(); Sleep(1); }`（`Run()` 在 `:90-93`） | **单主线程 + 1 条 SDK 异步 I/O 线程**（`SDKAsynHandler.cpp:589` `boost::thread thread1(run)`，curl+asio，回调经队列回主线程） | 无独立 timer | `SDKAsynHandler.cpp:780` 的 `Active::CreateActive` 是注释掉的死代码 |
| BalanceServer | `BalanceServer/BalanceServer.cpp:14-48` `while(true){ kbhit; Run()→INetSessionMgr::Update(); Sleep(1); }`（`:82-85`） | **单主线程** | 无独立 timer | 最简，线程创建计数 0 |
| Robot | `RobotConsole.cpp:33-72` `while(true){ pNetMgr->Update(); gRobotMgr->Update(curTime, delta); Sleep(1); }` | **单主线程**；`CRobotMgr::Start()` 只 `new CCClient`、不起线程（`RobotMgr.cpp:103-114`） | 时间驱动 `Update()` 遍历每个 robot 的 `OnHeartBeat`（`RobotMgr.cpp:191-199`） | `RobotMgr_NetThread.cpp` 文件名误导，grep 无任何线程创建 |

#### D7.2 · 共用基础设施线程（所有服，非业务）

全库第一方线程创建关键字命中：`UCore/src/net/linux/connectctrl.cpp:50`、`epollctrl.cpp:81`
（`pthread_create`），`UCore/src/net/win/connectctrl.cpp:86`、`iocpctrl.cpp:55`（`_beginthreadex`）
——网络 I/O 线程，对应 Java Netty boss/worker 只拆帧；`ELogging/ELogging/Logging.cpp:198`（日志 actor）；
`Share/DbgLib/DebugFx.cpp:81`（崩溃转储 handler，异常路径）。网络线程只投递 Buffer，
业务状态全部落在主线程 / actor 线程，与 Java 两级线程模型一致。

#### D7.3 · 对 8.2c 的判定

1. **绝不同构**：只有 SceneServer 是 N+1「每战斗 actor 线程」；其余 5 服都是单主线程
   `while(true)` tick，业务状态天然串行、零锁。8.2c 的「每服一条全局线程」对应 C++ 的
   **唯一主线程主循环**，各服 **SHALL NOT** 复制 SceneServer 的 actor 池，**SHALL NOT** 引入 per-battle actor。
2. **心跳语义逐服不同，SHALL NOT 套用统一全局常量**：gate 全局 100ms、central 每 tick +
   `m_BattleTimer`、balance / login / robot 无独立 timer（全靠主循环 `Update()`）、scene 每战斗 100ms
   （批次 3 已内聚到 `BattleActorRuntime`）。8.2c 建全局线程时 SHALL 按服配节拍。
3. **Java 现状偏差**：Java 各服散落独立 executor / scheduler（`VirtualExecutors` 命中 common 6、
   central 6、scene 3、robot 3、all-in-one 3、login 2、balance 1），C++ 原型是「单主线程 + 共用网络线程」。
   这些 Java 自造并发结构正是 8.2c / 8.3 要收敛的对象；收敛 SHALL NOT 只是「加一条全局线程」，
   还 SHALL 把逐服定时器语义一并归位。
4. **一处需显式记录的有意差异**：C++ 是「N 个 actor 承载多场战斗」，Java 是
   「每场战斗一个 `BattleActorRuntime` 虚拟线程」（虚拟线程成本极低带来的合理偏离），
   语义上 **不等于** C++ 的 N+1；此处 SHALL NOT 记为「已完整对齐」，避免后续误判。
5. **范围外**：C++ 有 `LogServer` 独立进程与 `ELogging` 日志 actor，Java 9 个模块无对应项；
   `GateServer/GSConsole` 亦为独立进程。均不属本次迁移范围，仅登记。

#### D7.4 · 复核口径

`cpp_lastwar` 只读；线程创建关键字为 `boost::thread` / `CreateThread` / `_beginthread` /
`pthread_create` / `Active::CreateActive` / `std::thread`，用 `grep -E` 统计（BRE 交替会静默零命中），
并排除 `CommonCPlus` / `ThirdFunc`。C++ 源文件为 GBK + CRLF，Read 工具直接解码中文注释。

### D8 · 进程级与 TCP 会话四层契约（补充决策）

按用户补充约束，进程级 DI 处理与每 TCP 连接会话 SHALL 按战斗内同等的四层架构严格处理：

- 两套契约各 4 个空标记接口，放 `common`（跨 9 个模块共用）：
  `common/layer/process/` 的 `ProcessController/Service/Dao/Pojo`；
  `common/layer/tcpsession/` 的 `TcpSessionController/Service/Dao/Pojo`。
- 与战斗内 `InBattle*` 三套并存、作用域互斥：一个类 SHALL 只实现其中一套里的恰好一个契约。
- 依赖单向 controller → service → dao → pojo；下层 SHALL NOT 反向依赖上层实现类型。
- 静态门禁 `ProcessLayerContractTest` 扫描 common 与 sceneserver 包，声明契约即自动纳入，
  检查形态 / 唯一 / 互斥 / 单向；各服模块在批次 8 按同一模板补本模块门禁。

层次归属（补充批次 1.5 给批次 1 三个类补标）：

| 类 | 契约 | 层次 |
|---|---|---|
| `SceneGlobalActorRuntime` | `ProcessController` | 进程级命令分发入口 |
| `SceneGlobalInbox` | `ProcessDao` | 进程级命令队列仓储 |
| `SceneGlobalCommand` | `ProcessPojo` | 命令数据载体（`extends`，仍为函数式接口） |

`common/handler/ServerSession` / `ClientSession` 的 `TcpSession*` 补标留批次 8；
本批先建契约、补标批次 1 三个类并跑通门禁，不动其它已提交生产代码。

* 备选 A：复用 `InBattle*` 一套契约覆盖三域。
  否决：进程级 / 战斗内 / TCP 会话生命周期不同，混用会让「恰好一个契约」与
  「无跨战斗共享状态」检查互相污染，且 `InBattle*` 只在 scene-server 模块可见。
* 备选 B：只写文档不建静态门禁。
  否决：项目规则要求文档类约束必须挂到强制执行点，否则视为未接入。

### 新类落点（按 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1）

| 新类 | 目录 | 层次 / 契约 | 理由 |
|---|---|---|---|
| `SceneGlobalActorRuntime`、`SceneGlobalInbox`、`SceneGlobalCommand` | `sceneserver/global/`（进程级，**不**实现 `InBattle*` 契约） | 进程级运行时，类比 dao / pojo 的普通集合 | 不在战斗内，实现 `InBattleService` 会再次造成问题 1 的语义错配 |
| `BattleHeartbeatTickSystem` | `battle/system/` | `InBattleService`（service 层） | 非 tick 之外的阶段推进属业务编排，落 system；由 `BattleTickDispatcher` 单行委托 |
| `BattlePathCache`（per-battle） | `battle/move/` | `InBattleService`（service 层） | 运行状态随战斗生命周期，按 4.1 落 service 并由 `@BattleScope` 持有 |
| `NavMapSnapshot`（不可变） | `move/astar/` | `InBattlePojo`（pojo 层） | 纯数据载体，构造后只读 |
| `ProcessGraphEntry`、`ServerBootstrapOrchestrator` | 各模块 `bootstrap/` | 进程级入口，不入四层 | 承接 Spring Boot 启动壳之后的图构建、启停与 Nacos 注册协调；`@SpringBootApplication` 启动壳保留在既有 `Application` 类，不由本类替代 |
| `MessageHandlerRegistry` + 各服 `*HandlerModule` | `common/registry/`、`*/di/` | 类比 dao（状态仓储）/ 编译期装配模块 | 显式集合替代容器反射扫描 |
| `ProcessController/Service/Dao/Pojo`、`TcpSessionController/Service/Dao/Pojo` | `common/layer/process/`、`common/layer/tcpsession/` | 空标记契约接口，不入四层实现 | 跨 9 模块共用；按 ISP 保持空，与 `InBattle*` 并存且作用域互斥（D8） |

`BattleSession` 在本 change 中 SHALL 只新增「线程门禁 + 单行委托」类改动（phase tick 委托、
销毁回调投递），SHALL NOT 新增业务状态容器或算法。

## Risks / Trade-offs

- **[风险] 全局线程成为单点瓶颈**：所有建战 / 销毁 / 路由串行。
  → 缓解：全局线程只做注册表与消息分发，不做寻路、伤害、AOI 等重计算；重逻辑仍在各战斗线程。
  压测前先记录单批命令耗时，超出阈值再评估按 battleId 分片（需另开 change）。
- **[风险] 全局线程内做阻塞 IO 会卡住整服**：
  → 缓解：DB / HTTP / Nacos 调用 SHALL 异步化，结果再投递回全局线程；全局线程内 SHALL NOT 阻塞等待。
- **[风险] 双向 command 出现循环等待或消息丢失**：
  → 缓解：销毁回调为单向 fire-and-forget，SHALL NOT 等待回执；队列满时 SHALL 记录业务日志并显式失败，
  SHALL NOT 静默丢弃；`BattleInbox` 的 `drainRemainingInputs`（`BattleActorRuntime.java:184-199`）语义保持。
- **[风险] 壳与图出现双轨入口（Spring 与图各持一份业务对象）**：
  → 缓解：按 D4 边界表，Spring Boot 壳 SHALL NOT 持有任何业务 bean、SHALL NOT 反查容器、
  SHALL NOT 向图传入 `ApplicationContext`；每批结束用 `git diff` 核对业务包内已无
  `@Component` / `@Service` / `@Autowired` 残留，且壳内无 `getBeansOfType` 调用。
- **[风险] 启动壳配置类被当作业务 bean 的注入来源，边界逐渐回潮**：
  → 缓解：壳配置类 SHALL 只输出普通配置值对象与外部客户端对象，SHALL NOT 暴露业务类型；
  图 Builder 的入参类型 SHALL 限定为配置 DTO / 框架客户端接口，`architecture-reviewer` 按此核对。
- **[风险] Dagger APT 顺序错误导致编译失败**（root `pom.xml:58-59`、scene `pom.xml:161-175`）：
  → 缓解：新增模块一律复用 root `pluginManagement` 的 `annotationProcessorPaths`，lombok 在前。
- **[风险] 删除锁后才发现存在未登记的跨线程入口**：
  → 缓解：D6 开工前先按 `battle-thread-ownership` 的越界清单再全量 grep 一次调用点；
  若发现新入口，先收口为 command 再删锁，SHALL NOT 直接删。
- **[风险] 心跳节拍从 1s 变 100ms 改变阶段推进时序**：
  → 缓解：`processBattlePhaseTick` 逻辑本身不变，只改驱动位置；`battle-phase-duration` 配置值不变；
  定向回归覆盖各阶段超时场景。
- **[风险] 分批提交后 change 长期处于活动状态**：
  → 缓解：按项目节奏逐批单独本地 commit、不 push，全部批次完成并同步主 spec 后才归档。
- **[风险] C++ 语义结论回写遗漏**：
  → 缓解：归档前按 `移植文档沉淀规则.md` 派 `doc-syncer`，主 agent 复核 `git status` 后提交。

## Migration Plan

按 `tasks.md` 的批次推进，每批：定向回归 → 单独本地 `git commit`（**不 push**）→ 勾选该批 tasks。
任一批回归失败 SHALL 就地修复或 `git revert` 该批 commit，SHALL NOT 带着失败继续下一批。
不引入功能开关 / 兼容桥接 / 双轨入口（避免长期残留）。
全部批次完成后：`openspec validate --changes` → 派 `doc-syncer` 回写 `SceneServerAnalysis`
→ 提交文档 → `openspec archive`（同步主 spec）→ 最后一批 commit。

回滚粒度为单批 commit；`git revert <hash>` 可回退某一批而不影响其它批次。

## 批次 8.2d-1 补充（用户要求「推进 8.2d，仍需拆子批」）

> 实测先行：按 import 区分 Spring 构造型注解与 Dagger `@Component` 根组件，校准出 188 个
> Spring 业务类（scene 61 / central 49 / common 27 / robot 24 / gate 8 / login 8 / balance 7 /
> all-in-one 4）、38 个启动壳配置类、7 个 Dagger 根组件；待清 `@Autowired` 145 / `@Value` 89。
> 粗统计会把 7 个 `*RootComponent.java` 误算进业务类，SHALL NOT 沿用。用户拍板「balance 试点」。
>
> **实测发现的硬依赖（tasks 原描述未登记）**：balance 的 5 个 `@MessageHandler` 由
> `common/handler/VirtualThreadNettyServer.java:151` 经 `MessageHandlerScanner` →
> `MessageHandlerRegistry`（构造器接收 `Collection<SimpleMessageHandler>`，由 Spring 按类型收集）
> 注册。清掉业务类 `@Component` 后，若不同步提供显式集合，handler 注册链会断；这正是顺延的
> **8.2b-2**「集合来源换图」所解决的事。本批不越界改 common，而是新增启动壳显式清单
> `BalanceServerConfiguration`（7 个 `@Bean`，bean 名沿用历史显式名）接续注册，使链路不断；
> 8.2d-2（其余 181 类）SHALL 在 8.2b-2 完成后推进。
>
> **图 owner 归属**：`ServerManager` 由 `BalanceSingletonModule` 用 `new` 构造（`@Provides @Singleton`），
> seed 收窄为只接收启动壳持有的 `ServiceDiscovery`；`init()` / `shutdown()` 去容器生命周期注解，
> 改由 `BalanceProcessGraphEntry` 在 `@PostConstruct` / `@PreDestroy` 显式调用，新增
> `public getServerManager()` 供显式清单登记。壳只引用图持有的实例，SHALL NOT 另行 new 业务对象。
>
> **all-in-one 连带修复**：构造器签名由无参改为 `(int, String)` 后，`AllInOneApplication` 的
> `@Import` 仍导入 `BalanceNettyServer.class` 会令 Spring 无法解析 int/String；改为导入
> `BalanceServerConfiguration.class`，并删除 `NettyServerBeans.balanceNettyServer()` 避免同名
> bean 定义冲突（all-in-one 启动参数 `allow-bean-definition-overriding=false`）。
> 该修复属编译/启动必需的连带改动，SHALL NOT 视为提前实施 8.2c-8b 的扫描收窄。
>
> **验证**：balance 定向 8 tests 全绿；`mvn clean install -DskipTests` 与全量 `mvn test`
> 九模块 BUILD SUCCESS；`openspec validate --strict` 通过；16 个改动文件全 CRLF、
> `git diff --check` 通过、全库 `new BalanceNettyServer()` 与 `seed.getServerManager` 零残留。
> 新增 `BalanceAnnotationMigrationTest` 静态门禁锁定「业务类零 Spring 注解 + 显式清单覆盖」，
> 防止后续批次回潮。

## 批次 8.2b-2a 补充（用户要求「继续 8.2b-2」，裁定「先切 common 来源」）

> 实测先行：全库 `@MessageHandler` **71 个**（tasks 写 72），common 3 / robot 21 / scene 33 /
> gate 6 / central 6 / login 1 / balance 1；其中 **37 个带 `@Autowired`**（scene 30 / gate 2 /
> central 4 / login 1）、仅 6 个有显式构造器。用 `@IntoSet` 的 `new Handler(dep)` 需要先把依赖
> 接进图（8.2d-2 领域），而 8.2d-2 又依赖集合来源先切 → 形成先后矛盾。用户裁定本轮先切
> common 来源，把「可替换的一处」先立起来，`@IntoSet` 全覆盖顺延 8.2b-2b 并与 8.2d-2 协同。
>
> **实测修正**：`CreateBattleHandler` 带全限定名 `@org.springframework.stereotype.Component`，
> D4 / 8.2b-1 补充里「唯一不带 @Component 的例外」已过时；真正无 `@Component` 的是 8.2d-1
> 清掉的 `BalanceLoginHandler`。本批 SHALL NOT 为 CreateBattleHandler 做特殊处理。
>
> **落地**：去掉 `MessageHandlerRegistry` / `MessageDeserializerScanner` / `MessageHandlerScanner`
> 的 `@Component`，新增 `common/di/ExplicitCollectionConfig`（唯一显式装配点，5 个 `@Bean`）与
> `ExplicitHandlerCollection` / `ExplicitDeserializerConfigCollection` 两个不可变 `ProcessPojo`
> 值对象。集合先由装配点 `List<T>` 声明式注入元素、`Set.copyOf` 固化；`VirtualThreadNettyServer`
> 的 `@Autowired` 字段与 framework 构造期注入链路零改动，故 all-in-one 与各模块共用同一装配点、
> 无第二 bean 定义。后续 8.2b-2b SHALL 只替换装配点两处元素来源为 `RootComponent.handlers()` /
> `configs()`，SHALL NOT 再改 registry / scanner / 框架。
>
> **由此解除 8.2d-2 的机制阻塞**：清业务类 `@Component` 后只需在这两处显式列出处理器 / 配置，
> 不再依赖容器按类型扫描；37 个带依赖 handler 的图接入仍需与 8.2b-2b 协同。
>
> **验证**：新增 `ExplicitCollectionConfigTest` 3 tests；common 定向 11 tests 全绿
> （`CommonHandlerComponentTest` / `MessageDeserializerScannerTest` 不回退）；
> `mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；7 个改动文件全 CRLF、
> `git diff --check` 通过、三处 `@Component` 零残留。

## 批次 8.2b-2b-1 补充（用户要求「继续，先 8.2b-2b」，按 tasks 既定 robot 试点）

> 实测先行：71 个 `@MessageHandler` 里 scene 33 个的依赖集中在 7 种类型，其中
> `SkillConfigManager`(20) / `PassiveSkillConfigManager`(4) / `UnitConfigManager`(3) /
> `RobotAiConfigManager`(2) **已在 scene seed 里**；缺的只有
> `EnhancedBattleSessionManager`(8) / `GateServerManager`(2) / `BattleMessageRoutingService`(1)。
> robot-client 21 个 handler 全部无参构造、零 `@Autowired` / `@Value` / 显式构造器，
> 故本批按 tasks 既定「robot 先试点」直接用 `@IntoSet` 的 `new` 构造，
> SHALL NOT 等 8.2d-2 先把依赖迁进图（带依赖模块用 seed 过渡态接入）。
>
> **all-in-one 冲突与解法（实测推导）**：`ExplicitCollectionConfig` 在 common 包，若各模块
> 各自定义 `ExplicitHandlerCollection` bean，all-in-one 的全包扫描会注册多个同类型 bean，
> 而启动参数 `allow-bean-definition-overriding=false` 会令启动失败。故新增
> `common/di/HandlerCollectionContribution` 函数式接口：各模块图入口实现它，装配点用
> `List<HandlerCollectionContribution>` 聚合（all-in-one 天然聚成全集）；尚未接入的模块
> 由 `List<SimpleMessageHandler> springHandlers` 回退到容器声明式收集。渐进接入不产生
> 第二装配点，也不需提前做 8.2c-8b 的扫描收窄。
>
> **落地**：`ExplicitCollectionConfig.explicitHandlerCollection` 改为 `HashSet` 合并两类来源后
> `Set.copyOf` 固化；robot 侧 `RobotHandlerModule`（21 条 `@Provides @IntoSet`）、
> `RobotRootComponent.handlers()`、`RobotProcessGraphEntry implements HandlerCollectionContribution`
> （`@PostConstruct` 建图后暴露集合、`@PreDestroy` 清空）。新增 `RobotHandlerCollectionTest`
> 2 tests 与 `ExplicitCollectionConfigTest` 聚合测试 1 条。
>
> **已知过渡态（显式登记，不静默放过）**：robot 21 个 handler 仍带 `@Component`，Spring bean
> 与图 `new` 实例并存；`MessageHandlerRegistry` 按 `getName()` 分组时后者覆盖前者，行为正确但
> 有重复实例。8.2d-2 清掉 `@Component` 后消失，届时 SHALL 去掉 `springHandlers` 回退参数。
>
> **验证**：common + robot 定向 7 tests 全绿（`RobotProcessGraphSmokeTest` 5 tests 不回退）；
> `mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；7 个改动文件全 CRLF、`git diff --check` 通过。

## 批次 8.2b-2b-2 补充（用户要求本轮连续推多块）

> 落地：login / gate / central / balance / scene 五模块各建 `*HandlerModule`（`@Provides
> @ElementsIntoSet`）、`*RootComponent` 加 `Set<SimpleMessageHandler> handlers()` 与
> `@BindsInstance springHandlers`、图入口实现 `HandlerCollectionContribution` 并在
> `@PostConstruct` 建图后暴露集合。与 robot（2b-1，零依赖逐条 `@IntoSet new`）不同，
> 这 5 个模块共 37 个 handler 带 `@Autowired` 依赖且依赖仍是 Spring bean，故采用
> 「启动壳 `@BindsInstance` 转发 + `@ElementsIntoSet`」过渡态；8.2d-2 清注解后
> SHALL 改为逐条 `@IntoSet` 由图构造，SHALL NOT 提前用 `new` 硬构造缺依赖实例。
>
> **回归失败与就地修复（遵守「不带着失败进入下一批」）**：初版把 `springHandlers` 设为
> 必填 `@BindsInstance`，令 `BattleSessions.<clinit>` 直接构建 `DaggerBattleRootComponent`
> 与各模块 SmokeTest 报 `IllegalStateException: java.util.List must be set`
> （scene-server 304 errors）。修复：5 个 RootComponent 的 builder 参数改 `@Nullable`
> 使绑定可选、5 个 HandlerModule 的 provider 对 null 返回 `Set.of()`、5 处 SmokeTest
> 构造器补 `List.of()`。全量恢复全绿。
>
> **已知过渡态**：各模块 contribution 的元素仍是 Spring 构造的 handler bean，与
> `ExplicitCollectionConfig` 的 `springHandlers` 回退是同一批实例（按引用去重），
> 故 2b-3 去掉回退后不会出现重复实例；all-in-one 聚合所有模块 contribution 亦为全集。
>
> **验证**：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；19 个改动文件全 CRLF、`git diff --check` 通过。

## 批次 8.2b-2b-3 补充（用户要求本轮连续推多块，第 2 块）

> 2b-1（robot 试点）与 2b-2（其余 5 模块）完成后，7 个模块图入口均实现
> `HandlerCollectionContribution`，故 `ExplicitCollectionConfig.explicitHandlerCollection`
> SHALL 去掉 `springHandlers` 回退参数，只按 `List<HandlerCollectionContribution>` 聚合。
> 各模块 contribution 的元素仍是 Spring 构造的 handler bean（过渡态），8.2d-2 清注解后
> 由图逐条 `@IntoSet` 构造，装配点接口不再变化；all-in-one 聚合所有模块 contribution 为全集。
>
> `DeserializerConfigSource` 集合（7 个 config）本批未换图，并入 8.2d-2：清 config 的
> `@Component` 时 SHALL 同步替换 `explicitDeserializerConfigCollection` 的来源，否则断链。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `ExplicitCollectionConfigTest` 4 tests 全绿；`openspec validate --strict` 通过。
> 2b-1/2b-2/2b-3 全部完成，8.2b-2b 与 8.2b-2 父项同步勾选。

## 批次 8.2d-2-1 补充（用户要求继续，login-server 试点）

> 实测先行：8.2d-2 剩余 178 个业务类，scene 61 / central 49 带大量 `@Autowired` /
> `@Value`，逐类改构造器注入规模过大，SHALL 按模块拆 4 个子批；本轮先做最小的
> login-server（8 类）。8.2b-2 已完成、contribution 聚合机制已就位，机制阻塞解除。
>
> 落地：清 8 个业务类的 `@Component` / `@Service`，新增 `LoginServerConfiguration`
> （8 个 `@Bean` 显式清单），`LoginServerApplication` 的 `@Import` 改导入该配置类；
> all-in-one 删 `NettyServerBeans.loginNettyServer()` 与 `@Import` 里的
> `LoginNettyServer.class`，避免同名 bean 定义冲突（与 8.2d-1 的 balance 联动同构）。
>
> **与 8.2d-1 模板差异（显式登记，不静默放过）**：本批保留字段 `@Autowired` /
> `@Value` / `@PostConstruct`，由 Spring 对 `@Bean` 返回对象执行字段注入与生命周期回调
> （all-in-one 既有 `new LoginNettyServer()` 已实证）；构造器注入收敛留后续子批，
> SHALL NOT 在本批引入双轨入口。8 个类仍是 Spring bean（显式清单），故各模块
> contribution 的 `List<SimpleMessageHandler>` 仍能收集，handler 注册链不断。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `LoginAnnotationMigrationTest` 2 tests；`openspec validate --strict` 通过。

## 批次 8.2d-2-2a 补充（用户要求本轮连续推多块，第 2 块：gate-server 试点）

> 落地：清 gate 8 个业务类的 `@Component`，新增 `GateServerConfiguration`（8 个 `@Bean`），
> `GateServerApplication` 的 `@Import` 改导入该配置类；all-in-one 删
> `NettyServerBeans.gateNettyServer()` 与 `@Import` 里的 `GateNettyServer.class`，
> 与 8.2d-1（balance）、8.2d-2-1（login）的联动同构，避免同名 bean 定义冲突。
>
> **回归失败与就地修复（不带着失败进入下一批）**：4 个类有带参构造器
> （`GateServerConnector` 需 `@Qualifier` 的 `ServerConnectionManager`；
> `CentralMessageForwarder` / `SceneMessageForwarder` 需 `GateServerConnector`；
> `SimpleLoginHandler` 需 `GateServerConnector` + `GateTokenService`），
> 初版 `new Xxx()` 编译失败，改为 `@Bean` 方法参数注入。
> `GateHandlerRegistrationTest`（8.2b-1 门禁）原断言 6 个 handler 带 `@Component`，
> 改为断言由 `GateServerConfiguration` 的 `@Bean` 覆盖，4 tests 恢复全绿。
>
> **待冒烟验证**：`GateTokenService` 按类型注入若存在多实现 bean 歧义，
> 单测未启动完整 Spring 上下文，留 8.2c-8b 冒烟确认；
> 8 个类仍由显式清单成为 Spring bean，contribution 的 `List<SimpleMessageHandler>`
> 收集不变，注册链不断。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。

## 批次 8.2d-2-2b 补充（用户要求继续推进 8.2d-2-2 注解迁移）

> 实测先行：robot-client 24 个业务类里 21 个是零依赖 `@MessageHandler`、且 8.2b-2b-1
> 已由 `RobotHandlerModule` 的 21 条 `@Provides @IntoSet` 在编译期图构造；common 27 类
> 含 12 个带参构造器且被全模块依赖、另有疑似死代码，SHALL 先实证调用点再动。
> 故本轮只做 robot 21 个 handler，3 个管理器/配置类与 common 顺延 2-2 后续子批。
>
> 落地：清 21 个 handler 的 `@Component` 与 stereotype import，**不新增 `@Bean` 清单**——
> 它们经 `RobotProcessGraphEntry implements HandlerCollectionContribution` 把
> `RobotRootComponent.handlers()` 暴露给 `ExplicitCollectionConfig` 聚合，注册链不断。
> 这是比 8.2d-2-1 / 2-2a（显式清单仍为 Spring bean）更彻底的形态：业务 handler
> 完全由图构造，壳不再持有这些 bean，对齐 A2「壳不持有业务 bean」。
>
> 实证复核：`robotclient/handler` 下 `stereotype.Component` 零命中；全库无具体 handler
> 类型的 `@Autowired` 注入点；`RobotHandlerModule` 的 `@IntoSet` 恰 21 条。
>
> 已知边界：all-in-one 中 robot 禁用时 `RobotProcessGraphEntry.initializeGraph()` 提前返回、
> `handlers()` 为空集，21 个 robot handler 不进入装配点集合；robot 不启用本就不需要它们，
> 留 8.2c-8b 启动冒烟确认。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `RobotHandlerAnnotationMigrationTest` 2 tests；`git diff --check` 通过。

## 8.2d-2-2 / 8.2d-3 前置实证补充（用户要求继续）

> **common 25 类调用点实证**：按 FQN import、短名引用、接口注入点三重核查，避免「零 import
> 即死代码」的误判（多个类通过接口被 Spring 按类型注入）。5 个活类均经接口注入：
> `GateTokenService`(7) / `DeserializerConfigSource`(12) / `ServiceDiscovery`(16) /
> `ServiceRegistry`(2)。9 个类三重零命中，为疑似死代码，按规则 SHALL 另开 change
> 实证后清理，SHALL NOT 在本 change 内顺手删除。3 个与 central-server 同名的类
> （`InventoryManager` / `QuestManager` / `CacheManager`）SHALL 按 FQN 复核。
>
> **robot 3 个管理器裁定点**：`RobotClientProperties` 带 `@ConfigurationProperties`
> 且 `AllInOneRobotConfig` 另有引用；`NacosServiceWatcher` / `RobotClientManager`
> 被 `RobotProcessGraphEntry` 构造器注入并进入 seed。三者构成「配置绑定 + 图入口 +
> all-in-one 联动」的耦合，SHALL 单独裁定后再清 `@Component`，不宜按 login/gate 模板硬套。
>
> **8.2d-3 约束**：`ApplicationContextProvider` 唯一活调用是
> `BattleMapNpcManager:143` 的 `getBean(NavMapManager.class)`。本批只删
> `getApplicationContext()` / `getBean(String)` 两个零调用点死方法；完整清理需把
> `NavMapManager` 从进程级 `ProcessSingletonSeed` 贯通到 `BattleAssembler`
> （当前由 `BattleSessionModule:56` 构造、只接收战斗级 `BattleSeed`），
> 是独立设计点，SHALL NOT 引入静态 holder 作为替代。
>
> 验证：删死方法后 `mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS。

## 批次 8.2d-2-3a 补充（用户裁定「8.2d-2-3 central 试点」，本轮实施）

> 实测先行：central 49 类按包分布，13 个 `@Repository` 中 11 个是 Spring Data JPA
> 接口（`extends JpaRepository`），由 `@EnableJpaRepositories` 生成代理，
> SHALL NOT 按 `@Bean new` 模板迁移；故首个试点选 `handler` 包 10 个类
> （仅 `SsAskAllCfgListHandler` 带参构造器，注入 `CsCfgFanoutService`）。
>
> 落地：清 10 个 handler 的构造型注解，新增 `CentralHandlerConfiguration`
> （10 个 `@Bean`，**沿用原 `@Component("central-...")` 显式 bean 名**，
> 与 scene / balance 同名类在 all-in-one 错开，SHALL NOT 改名），
> `CentralServerApplication` 的 `@Import` 改为
> `{CentralHandlerConfiguration.class, CentralNettyServer.class}`。
> `CentralNettyServer` 本批未动，避免触发 all-in-one `centralNettyServer` 同名 bean 联动。
>
> 沿用 8.2d-2-1 / 2-2a 过渡态（保留字段 `@Autowired` / `@Value`，由 Spring 对
> `@Bean` 返回对象处理），构造器注入收敛留后续子批。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `CentralHandlerAnnotationMigrationTest` 2 tests；`openspec validate --strict` 通过。
> 待 8.2c-8b 冒烟确认 `CsCfgFanoutService` 按类型注入与 all-in-one 同名 handler bean 名。

## 批次 8.2d-2-3b 补充（用户要求继续，central service 包试点）

> 落地：清 `centralserver/service` 4 个类的 `@Service`，新增
> `CentralServiceConfiguration`（4 个 `@Bean`，沿用原 `@Service("central-...")`
> 显式 bean 名，`userStatusService` 无前缀），`CentralServerApplication` 的
> `@Import` 追加该配置类并同步类注释。
>
> `UserStatusService` 是唯一带参构造器类（3 参数），由 `@Bean` 方法参数注入；
> `MatchmakingService` 是核心业务，被 `CentralProcessGraphEntry` 构造器注入、
> 进入 `CentralProcessSingletonSeed` 与 `CentralRootComponent.matchmakingService()`，
> 清注解后仍由显式清单注册为 Spring bean，图入口 / seed / handler 注入链不断。
>
> 沿用 8.2d-2-1 / 2-2a / 2-3a 过渡态（保留 `@Value` / `@PostConstruct` 字段处理），
> 构造器注入收敛留后续子批。
>
> 待 8.2c-8b 冒烟确认：`StatusRepository` / `StatusCache` 各有两个实现
> （`JdbcStatusRepository` / `JpaStatusRepository`、`CaffeineStatusCache` /
> `RedisStatusCache`），按类型注入的 `@Primary` / 条件生效情况单测未覆盖完整上下文。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `CentralServiceAnnotationMigrationTest` 2 tests；`openspec validate --strict` 通过。

## 批次 8.2d-2-3c 补充（用户要求继续迁移 central 剩余包）

> 实测先行：central 剩余 35 类中，`battle` 包 6 类全部无参构造、无 `@Conditional`、
> 带 `central-` 显式 bean 名，是最大的可套模板连续包；11 个 Spring Data JPA 接口
> 仍 SHALL NOT 按 `@Bean new` 迁移，`cache` 包多实现按条件激活需单独裁定。
>
> 落地：清 6 个 battle 类的构造型注解，新增 `CentralBattleConfiguration`
> （6 个 `@Bean`，沿用 `central-` 显式 bean 名），`CentralServerApplication` 的
> `@Import` 追加该配置类并同步类注释；新增 `CentralBattleAnnotationMigrationTest` 2 tests。
> 13 处 `@Autowired` 仍由 Spring 对 `@Bean` 返回对象处理（沿用过渡态）。
> `BattleManager` 被 `CentralProcessGraphEntry` 构造器注入、进入
> `CentralProcessSingletonSeed`，清注解后仍由显式清单注册为 Spring bean，注入链不断。
>
> 待 8.2c-8b 冒烟确认：配置值对象（如 `BattleRewardProperties`）经 `@Bean`
> 返回时的配置绑定生效情况。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。

## 批次 8.2d-2-3d 补充（用户要求继续迁移 connection / quest / 散类）

> 落地：清 11 个类的构造型注解，新增 `CentralMiscConfiguration`（11 个 `@Bean`，
> 沿用 `central-` 显式 bean 名与 `matchMgr` 原名），`CentralServerApplication` 的
> `@Import` 追加该配置类；启动壳现有 4 个显式清单配置类（handler / service / battle / 散类）。
>
> **回归失败与就地修复（不带着失败进入下一批）**：4 个类是 Lombok
> `@RequiredArgsConstructor`，由未初始化 final 字段生成带参构造器，初版 `new Xxx()`
> 编译失败；改为 `@Bean` 方法参数注入（`QuestManager` 4 参 / `GuildManager` 3 参 /
> `InventoryManager` 3 参 / `GuildHandler` 2 参）。另 5 个显式带参构造器同样处理，
> 其中 `CentralServerConnector` 保留 `@Qualifier(CentralConnectionManagerConfig.BEAN_NAME)`、
> `HeroOwnershipService` 保留 `@Value("${central.hero.fallback-hero-ids:}")`。
> 依赖均为 Spring Data 仓储接口（由 `@EnableJpaRepositories` 代理）或 `ObjectMapper`，
> 按类型注入，未改动任何仓储接口。
>
> 沿用过渡态（`@Autowired` 字段由 Spring 对 `@Bean` 返回对象处理）。
> 待 8.2c-8b 冒烟确认 `StatusRepository` / `StatusCache` 多实现按类型注入与
> `HeroOwnershipService` 的 `@Value` 绑定。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `CentralMiscAnnotationMigrationTest` 2 tests；`openspec validate --strict` 通过。

## 批次 8.2d-2-3e 补充（用户要求继续，2 个 NettyServer + all-in-one 联动）

> 落地：清 `CentralNettyServer` / `CentralGsNettyServer` 的 `@Component`，新增
> `CentralNettyConfiguration`（2 个 `@Bean`，沿用 `centralNettyServer` /
> `centralGsNettyServer` 历史 bean 名），`CentralServerApplication` 的 `@Import`
> 用该配置类替换 `CentralNettyServer.class`，启动壳现有 5 个显式清单配置类。
> 两个类各带 2 处 `@Value` 端口/主机字段，仍由 Spring 对 `@Bean` 返回对象处理。
>
> **all-in-one 联动**（与 balance / login / gate 同构）：删
> `NettyServerBeans.centralNettyServer()` 的 `@Bean`、`@Import` 里的
> `CentralNettyServer.class` 与对应 import。all-in-one 的 `@ComponentScan` 会扫到
> `CentralNettyConfiguration`，由它统一提供两个 NettyServer bean，避免同名 bean 定义
> 冲突；`ServerStateManager` 按历史 bean 名查找不受影响。
>
> 待 8.2c-8b 冒烟确认：all-in-one 按名 `getBean` 两个 NettyServer 与两处 `@Value` 绑定。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `CentralNettyAnnotationMigrationTest` 2 tests；`openspec validate --strict` 通过。

## 8.2d-2-3 范围裁定补充（cache / repository 实证与 scene 分布）

> 用户「继续」后先做前置实证，结论表明 central 剩余 16 类不属于「业务类注解清除」范围，
> 故本轮只登记裁定、不改代码。
>
> **cache / repository 三重条件语义**：
> - `CacheManager`：`@ConditionalOnClass(RedisConnectionFactory.class)` +
>   `@ConditionalOnBean(RedisTemplate.class)` +
>   `@ConditionalOnProperty(name="allinone.enable-redis", havingValue="true", matchIfMissing=true)`；
> - `CaffeineStatusCache` / `JdbcStatusRepository`：`@Profile({"all-in-one","dev-all-in-one"})`；
> - `RedisStatusCache` / `JpaStatusRepository`：`@Profile("prod")`；
> - 11 个 `extends JpaRepository` 接口：由 common 的 `SQLiteDataSourceConfig` /
>   `DatabaseConfig` 上 `@EnableJpaRepositories` 扫描生成代理，`@Repository` 是冗余标记。
>
> `@Profile` / `@ConditionalOn*` 在 bean 定义注册阶段判定，而非针对 `@Bean` 返回对象类型；
> 若把这 5 个条件类改成 `@Bean` 清单，条件语义会丢失（两个 profile 实现可能同时注册、
> 按类型注入 `StatusCache` / `StatusRepository` 时产生歧义）。故 SHALL 保留构造型注解，
> 登记为 8.2d-2-3 永久例外，不纳入清除范围。
>
> **scene 61 类实测**：`handler` 包 32 类（39 处 `@Autowired`、2 个带参构造器），
> 其余 29 类散在 18 个包。按 `@Bean` 显式清单模板时类仍是 Spring bean，
> scene contribution 的 `List<SimpleMessageHandler>` 收集不变，注册链不断；
> SHALL 按包分批（先散类试点、再 handler 分批），SHALL NOT 一次全量清除。
>
> 至此 central 可迁移的 33 类（2-3a~2-3e）全部完成。

## 批次 8.2d-2-3f-1 补充（用户要求继续，scene 首个子批）

> 实测先行：scene 61 类中 3 个带 `@Profile("!test")` 条件注解
> （`SceneNettyServer` / `SceneCfgSyncService` / `SceneServerConnector`），
> 与 central cache / repository 同理 SHALL NOT 清构造型注解；
> 其余 26 类无 `@Conditional` / `@Profile`。本批先做 9 个最小的零依赖散类。
>
> 落地：清 9 个类的构造型注解，新增 `SceneMiscConfiguration`（9 个 `@Bean`，
> `AIManager` 显式保留原 Spring 默认 bean 名），新增
> `SceneMiscAnnotationMigrationTest` 2 tests。`SceneServerApplication` 原本无
> `@Import`、靠 `@SpringBootApplication` 全包扫描，配置类同样被扫描注册，
> 故本批不改动启动类。
>
> `ProcessGraphEntry` 的 Lombok 构造器按类型注入 4 个 AppService /
> ConfigManager，清注解后仍由显式清单注册为 Spring bean，注入链不断。
> 9 个类的 `@Autowired` 字段仍由 Spring 对 `@Bean` 返回对象处理（沿用过渡态）。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。
> 待 8.2c-8b 冒烟确认图入口按类型注入与 `AIManager` bean 名保持。

## 批次 8.2d-2-3f-2 补充（用户要求继续，scene 第二子批）

> 落地：清 9 个 `@Service` / `@Component` 业务服务类的构造型注解，新增
> `SceneServiceConfiguration`（9 个 `@Bean`），新增
> `SceneServiceAnnotationMigrationTest` 2 tests。9 类均无参构造、无
> `@Conditional` / `@Profile` / `@Value`，27 处 `@Autowired` 由 Spring 对
> `@Bean` 返回对象处理（沿用过渡态）。
>
> `GateServerHandler` 是 `@MessageHandler`，由显式清单注册后仍被
> `List<SimpleMessageHandler>` 收集，`SceneHandlerModule` 的
> `@ElementsIntoSet` 与 contribution 链路不断；`BattleService` 被
> `ProcessGraphEntry` / `ProcessSingletonSeed` 按类型注入，清注解后仍是 Spring bean。
> `SceneServerApplication` 原本靠全包扫描，本批不改动启动类。
>
> 待 8.2c-8b 冒烟确认 27 处字段注入与图入口按类型注入。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。

## 批次 8.2d-2-3f-3 补充（用户要求继续，scene 第三子批）

> 落地：清 8 个带参/无参运行时散类的构造型注解，新增
> `SceneRuntimeConfiguration`（8 个 `@Bean`），新增
> `SceneRuntimeAnnotationMigrationTest` 2 tests。5 个带参构造器的依赖由
> `@Bean` 方法参数注入：`BattleHeroTypeAssigner` 注入 `UnitConfigManager` +
> `UserHeroConfigManager`（同包）、`BattleSessionRuntimeFactory` 注入
> `SceneProcessConfig`（bootstrap 启动壳配置）、`EnhancedBattleSessionManager`
> 注入三个注册表/工厂、`TargetSelectionService` 注入 `HatePolicy`、
> `BattleMessageParser` 注入 `EnhancedBattleSessionManager`。
>
> 依赖多为 2-3f-1 已提供的 bean（`BattleSessionRegistry` / `UserNetRegistry` /
> `DefaultHatePolicy`）或同配置类内 bean，按类型注入；
> `GateServerManager` 的 2 处 `@Value` 由 Spring 对 `@Bean` 返回对象处理。
> `SceneServerApplication` 原本靠全包扫描，本批不改动启动类。
>
> **至此 scene 非 handler 的可迁移 26 类全部完成**（2-3f-1 9 + 2-3f-2 9 +
> 2-3f-3 8）；剩余 3 个 `@Profile("!test")` 永久例外与 `handler` 32 类。
>
> 待 8.2c-8b 冒烟确认 `HatePolicy` 按类型注入与 `@Bean` 方法间依赖解析。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。

## 批次 8.2d-2-3f-4 补充（用户要求继续，scene handler 包收口）

> 落地：清 33 个 handler 的构造型注解（含 `CreateBattleHandler` 的全限定名
> `@org.springframework.stereotype.Component` 特例），新增
> `SceneHandlerConfiguration`（33 个 `@Bean`），`ReportGCMsgHandler` 沿用
> `sceneReportGCMsgHandler` 显式 bean 名与 central 侧错开；2 个带参构造器
> （`AskEnterBattleHandler` / `NotifyShopCfgListHandler`）由 `@Bean` 方法参数注入。
> 新增 `SceneHandlerAnnotationMigrationTest` 2 tests。
>
> 33 类仍是 Spring bean，contribution 的 `List<SimpleMessageHandler>` 收集不变，
> `SceneHandlerModule` 的 `@ElementsIntoSet` 与注册链不断。
>
> **8.2d-2-3 收口**：central 33 类（2-3a~2-3e）+ scene 59 类
> （2-3f-1 9 + 2-3f-2 9 + 2-3f-3 8 + 2-3f-4 33）全部完成；
> 剩余均为永久例外（central 16 类条件 / 框架声明、scene 3 类
> `@Profile("!test")`），SHALL NOT 纳入构造型注解清除范围。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。

## 批次 8.2d-2-2c 补充（用户要求继续，robot 3 个管理器）

> 落地：清 `RobotClientProperties` / `NacosServiceWatcher` / `RobotClientManager`
> 的 `@Component`，新增 `RobotServerConfiguration`（3 个 `@Bean`），新增
> `RobotManagerAnnotationMigrationTest` 3 tests。
>
> **配置绑定特例**：`RobotClientProperties` 类上的
> `@ConfigurationProperties(prefix = "robot.client")` 保留，由
> `ConfigurationPropertiesBindingPostProcessor` 对 `@Bean` 返回对象绑定；
> `RobotClientApplication` 的 `@EnableConfigurationProperties`（无参数）启用
> 绑定后处理器，本批不改动启动类、不在 `@Bean` 方法上重复标注以避免双重绑定。
> 绑定生效情况留 8.2c-8b 启动冒烟确认。
>
> `RobotProcessGraphEntry` 构造器按类型注入这 3 个对象、all-in-one
> `AllInOneRobotConfig` 以 `@Autowired(required = false)` 按类型注入，
> 清注解后仍由显式清单提供，注入链不断。
>
> robot 部分至此全部完成（2-2a gate / 2-2b 21 handler / 2-2c 3 管理器），
> 8.2d-2-2 父项剩余仅 common（9 个疑似死代码需另开 change、5 个按接口注入活类需裁定）。
>
> **（2026-11-16 归档联动订正）**上句「剩余仅 common」已过时：9 个疑似死代码 / 3 专属配套 / `communication` 包 9 类 + `ServerInstance` 由 change `audit-common-share-dead-beans` 全量清理，5 个按接口注入活类裁定为永久例外，3 组同名类完成 FQN 复核 + 权威清单订正；该 change 已归档、delta spec 同步到主 spec `common-share-bean-graph-retirement`。8.2d-2-2 父项当时保持未勾选。**（2026-11-16 tcpSession 归档二次联动）**`add-tcpsession-layer-contracts` 已补齐 5 个会话链类 `TcpSession*` 契约、启用正式门禁，同步主 spec `tcp-session-layer-contract` 并归档；8.2d-3 遗留收口，8.2d-2-2 / 8.2d-2 / 8.2d / 8.2 四级父项已全部勾选完成。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。

## 批次 8.2d-2-4a 补充（用户要求继续，deserializer 集合来源换图）

> 落地：新增 `DeserializerConfigContribution` 函数式接口与
> `SpringDeserializerConfigContribution` 默认贡献点（`@Component`，注入
> `List<DeserializerConfigSource>`），`ExplicitCollectionConfig` 的
> `explicitDeserializerConfigCollection` 参数改为
> `List<DeserializerConfigContribution>`，按 contribution 聚合、`HashSet` 合并后
> 固化，与 `explicitHandlerCollection` 完全对称。
>
> 与 8.2b-2b-1 的 handler 收敛同构：装配点 SHALL 只按 contribution 聚合，
> SHALL NOT 直接按类型扫描容器；`ExplicitCollectionConfigTest` 用
> `StubConfigContribution` 验证「容器里的 StubConfig bean 不被直接收集」。
>
> **已知过渡态**：元素仍由默认 contribution 从容器收集（7 个
> `*DeserializerConfig` 仍带 `@Component`）。后续 8.2d-2 清这些 config 的
> `@Component` 时 SHALL 由各模块显式清单 / 图集合提供 contribution，
> SHALL NOT 再依赖容器扫描；装配点接口不再变化。
> **（8.2d-2-4c 已兑现：见下文对应段落。）**
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；`git diff --check` 通过。
> 待 8.2c-8b 冒烟确认 7 个 config 仍被收集、反序列化注册链不断。

## 批次 8.2d-2-4b 补充（用户要求继续，all-in-one 4 类）

> 落地：清 `AllInOneStartupListener` / `ServerDependencyGraph` /
> `ServerHealthChecker` / `ServerStateManager` 的 `@Component`，新增
> `AllInOneConfiguration`（4 个 `@Bean`，启动监听器的带参构造器由方法参数注入），
> `AllInOneApplication` 的 `@Import` 追加该配置类，新增
> `AllInOneAnnotationMigrationTest` 2 tests。
>
> `ServerStateManager` 的 `@Autowired ApplicationContext` 按名查找保持不变：清注解后
> 仍由显式清单注册为 Spring bean，容器注入与按名 `getBean` 不依赖构造型注解。
>
> **门禁边界**：`all-in-one/pom.xml` 的 surefire 硬编码 `skipTests=true`，
> 门禁测试 SHALL 只作编译期 / 文档约束，运行期断言由 8.2c-8b 启动冒烟承担
> （与项目既有 all-in-one 无测试的现状一致，不改动 pom）。
>
> 验证：`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS；
> 2 个新增文件全 CRLF；`openspec validate --strict` 通过；`git diff --check` 通过。

## 8.2d-4a 门禁实测与既有违规补充（用户要求「实测公共包门禁暴露既有违规」）

> **实测方法**：临时探针 `CommonLayerContractProbeTest` 断言 D8「每 TCP 连接会话 SHALL
> 恰好声明一个 `TcpSession*` 契约」，跑 `mvn -pl common -Dtest=... test` 拿到确凿失败：
> `MultipleFailuresError` 5 条 `declares 0 TcpSession* contracts, expected exactly 1`
> （`ServerSession` / `ClientSession` / `VirtualThreadPerClientHandler` /
> `VirtualThreadServerFramework` / `MessageHandlerManager`）。探针跑红后删除，SHALL NOT
> 带失败断言合入（项目铁律「回归失败 SHALL 就地修复或 revert，不带失败进入下一批」）。
>
> **门禁盲区（本次新发现）**：scene-server 的 `ProcessLayerContractTest` 用
> `IMPLEMENTATIONS = 扫描类 ∩ 已声明契约`，四项检查（形态 / 唯一 / 互斥 / 单向）只作用于
> 已声明契约的实现类，SHALL NOT 发现「按 4.2/D8 应声明却未声明契约」的类。因此零实现的
> `TcpSession*` 契约长期不使门禁变红 —— 门禁绿 ≠ 契约覆盖合规。
>
> **落地**：新增 `common/.../layer/CommonLayerContractTest`，与 scene-server 同构（四项合规、
> 扫描 common 包、声明即自动纳入，SHALL NOT 手工登记），满足 4.2「每个模块 SHALL 提供静态门禁」。
> 内含 `@Disabled("8.2d-3 待办")` 测试显式列出 5 个违规类与实测证据，跑绿（5 tests / 0 failures /
> 1 skipped）；违规以「@Disabled 待办 + tasks/design follow-up」显式登记，SHALL NOT 静默放过。
>
> **误报排除**：各服 `*ProcessGraphEntry` implements `HandlerCollectionContribution`（能力接口，
> 非四层契约）；各服 `*GlobalActorRuntime extends ProcessGlobalActorRuntime`（后者 implements
> `ProcessController`），继承链满足恰好一个契约，不计违规。
>
> **待裁定**：补 `TcpSession*` 契约涉及层次归属（会话归 service/dao 哪一层、处理链哪些纳入），
> 是 8.2d-3 的既有待办；SHALL 另开 change 或用户裁定后处理，处理完 SHALL 启用 `@Disabled` 断言。
>
> 验证：`mvn clean test` 与 `mvn clean install -DskipTests` 九模块 BUILD SUCCESS；
> `openspec validate --strict` 通过；门禁文件全 CRLF；`git diff --check` 通过。

## 批次 8.2d-2-4c 补充（用户「先推其余收尾批次」，清 7 个 DeserializerConfig 的 @Component）

> **实测范围**：全库 Grep 确证 7 个 `*DeserializerConfig`（balance / central / gate / login / robot / scene / common-heartbeat）全部 `implements DeserializerConfigSource`、全部带 `@Component`、全部无带参构造器与字段注入；除自身声明、scene 侧 1 个读类注解的 `SceneServerDeserializerRegistrationTest`、以及 2 处注释引用外，**零生产引用点**。清构造型注解不会断其它链路。
>
> **落地**：① 删 `SpringDeserializerConfigContribution` 的 `List<DeserializerConfigSource>` 按类型注入，收窄并重命名为 `CommonDeserializerConfigContribution`，只显式贡献 common 自身心跳配置；② 6 个 `*ProcessGraphEntry` 同时实现 `DeserializerConfigContribution`，`configs()` 各返回本服 config，与既有 `HandlerCollectionContribution` 对称（entry 保留 `@Component`，作为框架装配点由 `List<DeserializerConfigContribution>` 自动收集，不新增 `@Bean`）；③ 7 个 config 删 `@Component`。独立部署时只收集「本服 entry + common contribution」= 2 个 config，与改造前按类型扫描的可见范围等价；all-in-one 收齐 7 个。`ExplicitCollectionConfig` 装配点接口零改动（仍 5 个 `@Bean`），兑现 8.2d-2-4a 登记的「清 config 注解时 SHALL 只替换 contribution 元素来源、SHALL NOT 再依赖容器扫描」。
>
> **门禁**：`ExplicitCollectionConfigTest` 新增 `heartbeatConfigShallBeContributedExplicitly`，断言心跳 config 无 `@Component`、贡献点恰好提供 1 个该实例、且旧过渡点类名 `Class.forName` 抛 `ClassNotFoundException`（语义锁：防止按类型扫描的过渡态复活）。6 个模块各自的 config / entry 静态门禁顺延 8.2d-4 铺开时统一补，见 tasks follow-up。
>
> 验证：`mvn clean test`（10 模块 BUILD SUCCESS，common 门禁 5 tests / 0 failures）、`mvn clean install -DskipTests`（10 模块 BUILD SUCCESS）、`openspec validate --strict` 通过、`git diff --check` 通过、15 个变更文件全 CRLF。

## 批次 8.2d-3a 补充（用户「继续」，容器反查清理）

> **实测**：`ApplicationContextProvider` 经前序子批清理后仅剩 `getBean(Class<T>)` 一个方法，唯一生产调用点 `BattleMapNpcManager:143`（`loadMapData` 里取 `NavMapManager`）；`BattleMapNpcManagerTest:100` 依赖「返回 null → fallback 默认地图」。`NavMapManager` 已由 `SceneRuntimeConfiguration.navMapManager()` 显式建 Spring bean，经 `ProcessGraphEntry` 进 `ProcessSingletonSeed`，`ProcessSingletonModule:47` 已有 `@Provides @Singleton NavMapManager`。
>
> **落地**：按 design follow-up（8.2d-3 设计约束），把 `NavMapManager` 作为 `BattleSessionModule.provideBattleSession` 的新增参数（Dagger 编译期从进程级图的转发绑定注入，与既有 10 个 config 参数同构），经 `BattleAssembler` 构造器传入 `BattleMapNpcManager` 的字段与构造器；`BattleSeed` 保持纯 战斗级入参，SHALL NOT 混入进程级单例。`forStandalone` 传 `null`，`loadMapData` 保留 null 回退默认地图，行为与改造前 `getBean` 返回 null 等价。删除 `ApplicationContextProvider` 类与静态反查 import，SHALL NOT 用静态 holder 替代容器反查。
>
> **范围边界与裁定**：8.2d-3 父项里的「补 `TcpSession*` 契约」按用户裁定留在 8.2d-4a follow-up（5 个违规、`@Disabled` 待启用），本批跳过，父项保持未勾选。all-in-one 的 `ServerStateManager` / `AllInOneServerInitializer` 编排 `getBean` 属启动壳范围，承接 8.2d-2-4b 决策登记为永久例外，SHALL NOT 纳入本批。
>
> **门禁 / 语义锁**：`BattleMapNpcManagerTest` 新增 `loadMapData_injectedNavMapManager_shouldBeUsed`（验证注入的 `NavMapManager.getNavMap()` 被调用且结果写入 session）与 `applicationContextProviderShallNotExist`（`Class.forName` 旧类名必须抛 `ClassNotFoundException`）。
>
> 验证：`mvn clean test`（10 模块 BUILD SUCCESS，Dagger APT 解析新增参数通过，`BattleMapNpcManagerTest` 31 tests / 0 failures、`StaticBuildingSpawnTest` 2 tests / 0 failures）、`mvn clean install -DskipTests`（10 模块 BUILD SUCCESS）、`openspec validate --strict` 通过、`git diff --check` 通过、6 个变更文件全 CRLF。

## 批次 8.2d-4b 补充（用户「继续」，各服静态门禁铺开）

> **实测**：全库 14 个 `Process*` / `TcpSession*` 契约实现类（common 6、central 2、balance / gate / login / robot / scene 各 1、all-in-one 0）；既有门禁只有 scene 的 `ProcessLayerContractTest`（扫 common + sceneserver）与 common 的 `CommonLayerContractTest`（8.2d-4a，扫 common）。各模块 pom 无 common test-jar 依赖，且 `mvn test` 阶段不产出 test-jar（在 package 阶段），故 SHALL NOT 引入跨模块测试依赖；按项目既有模式（8.2d-4a 复制 scene 模板）按模板生成。
>
> **落地**：给 gate / login / central / balance / robot / all-in-one 各生成一份 `<模块>LayerContractTest`，与既有模板同构（形态 / 唯一 / 互斥 / 单向四项，扫描 common + 本模块包，声明契约即自动纳入，SHALL NOT 手工登记）。5 个有本服 config 的模块门禁内补 8.2d-2-4c 顺延的「config 无 `@Component` + entry 实现 `DeserializerConfigContribution`」断言；scene 的同类断言补进既有 `SceneRuntimeAnnotationMigrationTest`。`all-in-one` 无本服 config / entry，门禁只做四项合规；其 surefire 硬编码 `skipTests=true`，门禁只作编译期 / 文档约束（运行期由 8.2c-8b 冒烟承担），Javadoc 已注明。8.2d-4 父项的「核对三套契约作用域互斥与依赖单向」由各门禁的 `scopesAreNotMixed` / `dependenciesAreOneWay` 覆盖。
>
> **范围边界**：未复制 common 的 `@Disabled` 待办断言；5 个 `TcpSession*` 零契约违规按用户裁定仍留 8.2d-4a follow-up，`@Disabled` 未启用。
>
> **格式**：生成后 `mvn spotless:apply` 修正 balance / central 的 import ASCII 顺序（模块名小于 `common`），6 个新文件全 CRLF。
>
> 验证：`mvn clean test`（10 模块 BUILD SUCCESS，5 个新门禁各 5 tests / 0 failures，`SceneRuntimeAnnotationMigrationTest` 3 tests / 0 failures，`CommonLayerContractTest` 5 tests / 1 skipped）、`mvn clean install -DskipTests`（10 模块 BUILD SUCCESS）、`openspec validate --strict` 通过、`git diff --check` 通过。

## 8.2c-8b 收窄扫描前置实测（阻塞登记，本轮未改生产代码）

> **实测**：`AllInOneApplication` 的 `@ComponentScan` 扫 8 个 basePackages。全库精确统计（排除 7 个 Dagger `@Component`）共 115 个 Spring 构造型注解：`@Configuration` 36、`@Component` 53、`@Repository` 13、`@Service` 8、`@ConfigurationProperties` 4、`@Aspect` 1。
>
> **阻塞判定**：8.2d 已清「可迁移部分」（central 33 + scene 59）并登记永久例外与需另开 change 的 common 25 类，但 scene `config` 下约 20 个 `*ConfigManager`、common `share` 下的 `@Service` / `@Component`、6 个 `*ProcessGraphEntry`、以及 36 个 `@Configuration` 自身**仍靠组件扫描注册**。把 `@ComponentScan` 收窄到「只扫启动壳配置包」会让这些 bean 全部丢失 → 启动失败。all-in-one 的 surefire 硬编码 `skipTests=true`，启动冒烟依赖 Nacos（无本地兜底），本环境无法验证注册链完整性，故 SHALL NOT 盲改。
>
> **非障碍**：11 个 Spring Data JPA 仓储接口由 `@EnableJpaRepositories(basePackages=根包)` 独立扫描，不受 `@ComponentScan` 收窄影响；`@ConfigurationProperties` 改显式 `@Bean` / `@EnableConfigurationProperties` 即可继续绑定。
>
> **拆批建议**：8.2c-8b-1 剩余可迁移注解按模块分批显式化（含把各模块 `*Configuration` 全部 `@Import` 进 all-in-one；scene `ProcessGraphEntry` 的 Lombok 约 24 参构造器需逐参核对）；8.2c-8b-2 收窄 `@ComponentScan` + Grep 门禁；8.2c-8b-3 启动冒烟（Nacos 环境，由用户执行）。折中口径「必要子包白名单 + Grep 门禁」偏离「SHALL NOT 扫描业务包」原口径，需用户明确裁定。
>
> 本轮仅登记实测结论与拆批建议，未改生产代码；验证：`openspec validate --strict` 通过、`git diff --check` 通过。

## 批次 8.2c-8b-1a 补充（用户裁定「按拆批先清剩余注解」，5 个图入口显式化）

> **落地**：清 `Login` / `Balance` / `Gate` / `Central` / `Robot` 5 个 `*ProcessGraphEntry` 的 `@Component`，各模块新建 `*GraphEntryConfiguration`（1 个 `@Bean`，构造器依赖由 `@Bean` 方法参数注入，`@Qualifier` 保留）。5 个 entry 仍是 Spring bean，字段注解与两个 contribution 接口不变，注册链不断；各模块 `*Application` 全包扫描 / all-in-one 8 包扫描都会注册新配置类，独立部署与 all-in-one 均不受影响。
>
> **范围边界**：scene `ProcessGraphEntry` 留 8.2c-8b-1b —— Lombok `@RequiredArgsConstructor` 约 24 个 final 字段，显式 `@Bean` 需逐参核对，且运行时按类型注入无法本地启动验证（Nacos 不可用），SHALL NOT 与简单 5 个一起盲改。收窄 `@ComponentScan`、36 个 `@Configuration` 的显式 `@Import` 收口、scene `config` 约 20 个 `*ConfigManager` 与 common `share` 的注解显式化，均留后续子批（见 8.2c-8b 前置实测段落）。
>
> **门禁 / 实证**：8.2d-4b 铺开的 5 个模块 `*LayerContractTest` 各补一条 `assertNull(<Entry>.class.getAnnotation(Component.class))` 断言（防止回退）；全库 Grep 实证 6 个 entry 中仅 scene 保留 `@Component`、5 个配置类各 1 个真实 `@Bean`。
>
> 验证：`mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过、5 个新配置类全 CRLF。

## 批次 8.2c-8b-1b 补充（用户「继续」，scene 图入口显式化）

> **落地**：清 `ProcessGraphEntry` 的 `@Component`（保留 Lombok `@RequiredArgsConstructor`），新建 `SceneGraphEntryConfiguration`。其 `@Bean` 方法的 **24 个参数按 `ProcessGraphEntry` 的 final 字段声明顺序逐项注入**（`springHandlers` → `config` → `runtimeFactory` → `navMapManager` → 9 个配置管理器 / 运行时组件 → 6 个 AppService → `gateServerManager`），与 Lombok 生成的构造器签名一一对应；`mvn clean test` 编译通过即证明参数类型与顺序匹配（错序 / 漏项会编译失败）。同包 9 个 `*ConfigManager` 无需 import；`SceneServerApplication` 的 `excludeFilters` 不排除新配置类。
>
> **等价性**：改造前 `@Component` 构造器按类型解析这 24 个依赖，改造后 `@Bean` 方法参数按类型解析同一组依赖，来源不变（`SceneRuntimeConfiguration` / `SceneMiscConfiguration` / `SceneServiceConfiguration` 的 `@Bean` 与残留 `@Component`）；`@PostConstruct` / `@PreDestroy` 仍由 Spring 对 `@Bean` 返回对象处理，SHALL NOT 引入双轨入口。运行时按类型注入的歧义 / 循环依赖仍需 8.2c-8b 启动冒烟（Nacos 环境）确认，本环境无法验证。
>
> **实证 / 门禁**：全库 Grep 6 个 `*ProcessGraphEntry` 全部零 `@Component`、6 个 `*GraphEntryConfiguration` 各 1 个真实 `@Bean`；`SceneRuntimeAnnotationMigrationTest` 补 `assertNull(ProcessGraphEntry.class.getAnnotation(Component.class))` 防止回退。至此 6 个图入口显式化全部完成（1a 的 5 个 + 1b 的 scene）。
>
> 验证：`mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`SceneRuntimeAnnotationMigrationTest` 3 tests / 0 failures、`openspec validate --strict` 通过、`git diff --check` 通过、新配置类全 CRLF。

## 批次 8.2c-8b-1c-A 补充（用户「继续」，29 个配置类显式 @Import 收口）

> **落地**：新建 `AllInOneImportConfiguration`（`@Configuration` + `@Import`），作为各模块显式 bean 清单 / 图入口配置类的唯一显式装配点；`AllInOneApplication` 的 `@Import` 追加该类，原有 4 项保持不变。清单共 29 个类：`ExplicitCollectionConfig` 1、balance 2、gate 3、login 3、robot 2、scene 7、central 9、all-in-one 2，全部类级别无 `@Conditional` / `@Profile`。
>
> **去重语义**：当前 `@ComponentScan` 仍扫 8 个包，`ConfigurationClassParser` 按类名对「`@Import` + 扫描」的同一配置类去重，SHALL NOT 出现双轨入口；本批不改扫描范围、不动任何业务类，编译期即可验证 29 个类全部可解析。收窄扫描后这些配置类不再依赖扫描注册。
>
> **范围边界（留 1c-B）**：9 个带条件配置类未纳入 —— `common.share.config.*` 的 `AutoConfiguration`（自带 `@Import` 链）、`DevAllInOneAutoConfiguration`、`SQLiteDataSourceConfig`、`DataAccessConfig`、`AllInOneConfig`，`common.share.cache.CacheConfig`、`common.share.persistence.DatabaseConfig`、`allinone.config.DataSourceConfig`、`centralserver.config.RedisConfig`。`@Import` 不绕过 `@Profile` / `@ConditionalOn*`，但显式导入可能改变 `@ConditionalOnMissingBean` 的解析顺序，且 all-in-one `skipTests=true`、启动冒烟依赖 Nacos（本地不可验证），故 SHALL 与 1d 收窄扫描同批处理。
>
> **实证 / 验证**：全库 Grep `AllInOneImportConfiguration` 的 `@Import` 条目 29 条且无重复；`mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过、新文件全 CRLF。all-in-one 的 surefire 硬编码 `skipTests=true`，本批覆盖情况以 Grep 实证 + 编译期解析为证据，运行期注册链仍待 1e 启动冒烟确认。

## 8.2c-8b 启动冒烟回归修复（两处 Spring 循环依赖，用户实证）

> **实证**：用户 `mvn clean install` 后启动 all-in-one 失败，`logs/all-in-one-server.log:9539` `APPLICATION FAILED TO START`、`:10147` `BeanCurrentlyInCreationException`。诊断块 `:9544-9563` 给出第一环（balance），本地启动验证第二轮日志 `:13220-13233` 给出第二环（robot）。
>
> **根因**：8.2c-8b-1a / 1b 把 6 个图入口从 `@Component` 改为 `*GraphEntryConfiguration` 的 `@Bean` 方法参数注入后，`ExplicitCollectionConfig.explicitHandlerCollection` 聚合全部 `HandlerCollectionContribution` 时会在**创建期立即解析**图入口参数。而图入口参数中包含依赖 `MessageHandlerScanner` / `ServerManager` 的对象，形成 Spring 默认禁止、三级缓存无法解开的构造器级循环：`explicitHandlerCollection → 图入口 → 业务 bean → MessageHandlerScanner → explicitHandlerCollection`。
>
> **修复**：在环的闭合边注入 `@Lazy` 代理，使创建期不解析真实 bean、推迟到首次使用时：① `BalanceServerConfiguration` 4 个 handler 的 `ServerManager` 参数；② `RobotGraphEntryConfiguration` 的 `RobotClientManager` 参数。两处均为配置类参数级别的局部改动，SHALL NOT 改动业务类或引入全局结构。
>
> **验证**：第三轮本地启动实证新增日志 `BeanCurrentlyInCreationException` **计数 0**，Bean 创建阶段完整走通；其后 `BindException: Address already in use` 系 `127.0.0.1:30001` 被 `idea64.exe`（PID 57868）占用，属环境端口冲突、与代码无关（SHALL NOT 擅自停止用户 IDE 进程）。`BalanceAnnotationMigrationTest` / `RobotManagerAnnotationMigrationTest` 各补 `@Lazy` 断言（各 4 tests / 0 failures）；全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过。
>
> **教训与后续**：`mvn clean test` 不启动完整 Spring 上下文（all-in-one surefire 硬编码 `skipTests=true`），此前多批全绿未能覆盖运行时注册链；本 change 登记的「运行时按类型注入需启动冒烟确认」风险被本次冒烟证实。建议冒烟后未坚持、继续推进 1a/1b/1c-A 属判断失误。8.2c-8b 的 1c-B（带条件配置类）/ 1d（收窄扫描）在用户释放 30001 并复跑启动确认前 SHALL NOT 继续推进。 **（冒烟结论补写见下一节：用户 18:08 复跑无循环依赖、仅端口占用；本地端口空闲时启动实证通过，该约束就「代码运行时注册链」而言已解除。）**

## 8.2c-8b 启动冒烟结论补写（端口冲突与最终实证）

> **用户复跑（18:07:37，PID 23208）**：`logs/all-in-one-server.log` 全新日志中**无 `BeanCurrentlyInCreationException`、无循环依赖诊断块**，证明 fix-1 的两处 `@Lazy` 修复生效、Bean 创建阶段完整走通。失败点为 `:11011` `Starting LoginServer on port: 30001` → `:11022` `Address already in use: bind` → `:11096` / `:13580` `java.net.BindException: Address already in use: bind`；`Starting LoginServer on port` 仅 1 次，排除同 JVM 重复 bind；各分模块日志无 ERROR。属启动时刻 `127.0.0.1:30001` 被外部进程占用（上一轮实证 `idea64.exe` PID 57868），与代码无关。
>
> **本地最终实证**：用用户重编译的同一 `all-in-one-1.0.0.jar`（18:05:39）在 30001 空闲时 `timeout 55 java -jar` 启动 —— `RUN_EXIT=124`（进程持续运行）、新增日志 `BeanCurrentlyInCreationException` 0 / `BindException` 0 / `Started AllInOneApplication` 1，`:15402` `Started AllInOneApplication in 28.178 seconds`，`:15409-15414` 五服按依赖序 `All 5 core servers verified in dependency order`，5 个 `VirtualThreadServerFramework Initialized` 齐全；验证进程退出后 30001 / 51001 已释放、无残留 all-in-one java 进程（仅 Nacos PID 34120）。
>
> **结论**：代码运行时注册链已实证走通；用户环境剩余动作仅启动前 `netstat -ano | findstr :30001` 确认无占用（或停掉 IDEA 旧 Run 会话）。9.2 父项 SHALL NOT 勾选：本轮只实证启动成功 + 五服按序就绪，仪表盘 / 日志无 `[CONFIG ERROR]` / 缺 Nacos 显式失败三项验收口径未验证。fix-1 登记的「冒烟复跑通过前 1c-B / 1d 暂停」就「代码运行时注册链」而言已解除，后续子批仍按用户裁定推进。
>
> 验证：`openspec validate --strict` 通过、`git diff --check` 通过、两个 md 保持纯 LF。本批仅文档补写，未改生产代码。

## 批次 8.2c-8b-1c-B-1 补充（9 个带条件配置类 @Import 收口）

> **落地**：`AllInOneImportConfiguration` 的 `@Import` 由 29 项扩到 **38 项**，补齐 1c-A 留待处理的 9 个带条件 / 自动配置类：`common.share.config.*` 5 个（`AutoConfiguration` 自带 `@Import` 链，排首位以保留链处理顺序）、`common.share.cache.CacheConfig`、`common.share.persistence.DatabaseConfig`、`allinone.config.DataSourceConfig`、`centralserver.config.RedisConfig`。
>
> **条件语义**：逐类核对 9 个类的 `@Profile` / `@ConditionalOnProperty` / `@ConditionalOnClass` / `@ConditionalOnMissingBean` 与两处 `@EnableJpaRepositories`。`@Import` 不绕过条件，与当前 `@ComponentScan` 按类名去重；`AutoConfiguration` 链内 3 个类与清单重复项由 Spring 去重，SHALL NOT 出现双轨入口。此前登记的「`@Import` 可能改变 `@ConditionalOnMissingBean` 解析顺序」风险，本批由 all-in-one 启动实证核对。
>
> **覆盖度实证**：全库顶层 `@Configuration` 类 39 个 = `@Import` 清单 38 项 + `AllInOneImportConfiguration` 自身（由 `AllInOneApplication` 的 `@Import` 直接导入）；清单中非顶层配置类 0。至此配置类已全部显式化，1d 收窄 `@ComponentScan` 时不再有配置类丢失风险。
>
> **验证**：全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过。all-in-one 启动实证（30001 空闲、Nacos 8848 在跑）：`RUN_EXIT=124`、`Started AllInOneApplication` 1、`All 5 core servers verified in dependency order` 1、`BeanCurrentlyInCreationException` 0、`BindException` 0、新增日志无 ERROR、端口已释放 —— 条件语义不变、注册链正常。
>
> **剩余**：1c-B-2 处理 scene `config` 包 14 个 `@Component` 与 common `share` 11 个构造型注解（这些是 1d 收窄后仍会丢失注册的业务类）；之后才是 1d 收窄 `@ComponentScan` + Grep 门禁。

## 批次 8.2c-8b-1c-B-2 补充（scene config 14 个配置管理器显式化）

> **落地**：清 `sceneserver/config` 包 14 个配置管理器 / 配置类的 `@Component`，新建 `SceneConfigManagerConfiguration`（14 个 `@Bean`，全部 `new Xxx()` 无参构造）。其中 `BattleFinishProtectConfig` / `BattlePhaseDurationConfig` 原带显式 bean 名，由 `@Bean("battleFinishProtectConfig")` / `@Bean("battlePhaseDurationConfig")` 沿用，SHALL NOT 使按名查找失效。14 个类均无 `@Conditional` / `@Profile`；字段上的 `@Value` / `@Autowired` / 一处 `@PostConstruct` 仍由 Spring 对 `@Bean` 返回对象处理，SHALL NOT 引入双轨入口。`AllInOneImportConfiguration` 的 `@Import` 由 38 项扩到 **39 项**。
>
> **范围按既有裁定收窄**：common `share` 11 个构造型注解类本批 SHALL NOT 动。4 个带 `@ConditionalOnClass` / `@ConditionalOnProperty`（`CacheManager` / `MessageBus` / `DistributedLock` / `ServerRegistry`）属条件 bean 永久例外，清注解会丢条件语义；7 个已在 8.2d-2-2 follow-up 登记「疑似死代码，SHALL 另开 change 实证后清理，SHALL NOT 在本 change 内顺手删除」；`SQLiteDataAccessService` 与 `AutoConfiguration` 的 `@ConditionalOnMissingBean(DataAccessService)` 链耦合，显式化会改变条件 bean 的创建结果。三者登记为 1c-B-3 / 另开 change，SHALL NOT 静默放过。
>
> **验证**：全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`SceneConfigManagerAnnotationMigrationTest` 2 tests / 0 failures（14 类零构造型注解 + 清单覆盖）、全库 Grep 实证 14 类零 `@Component` / 14 个 `@Bean` / `@Import` 39 项、`openspec validate --strict` 通过、`git diff --check` 通过、新文件全 CRLF。all-in-one 启动实证（30001 空闲、Nacos 8848 在跑）：`RUN_EXIT=124`、`Started AllInOneApplication` 1、`All 5 core servers verified in dependency order` 1、`BeanCurrentlyInCreationException` 0、`BindException` 0、`[CONFIG ERROR]` 0、无 ERROR 行、端口已释放 —— 14 个配置管理器改为显式清单后注册链正常。
>
> **剩余**：1c-B-3 按既有裁定另开 change 处理 common share 的条件 / 死代码 / 条件链耦合类；1d 收窄 `@ComponentScan` + Grep 门禁（收窄前 SHALL 确认剩余靠扫描注册的类已全部有显式落点）。

## 批次 8.2c-8b-1c-B-3 补充（common share 实证与按类显式导入）

> **实证修正**：全库统计 11 个 common `share` 构造型注解类的引用点，仅 `SQLiteDataAccessService` 有外部引用（FQN import 2 + 短名 2），`CacheManager` 的 4 处短名命中全是 central 同名类，其余 9 类零 FQN / 零短名引用。但 all-in-one 启动日志显示这些类**并非运行时死代码**：均被扫描注册，`SQLiteDataAccessService` 被创建 2 个 bean，`DataAccessManager` 构造器注入 `sqliteDataAccessService`，`PerformanceAspect` / `CacheManager` / `LoadBalancer` 等均被创建。故 SHALL NOT 仅凭「零 Java 引用」删除，删除前须按运行时 bean 依赖图再实证（承接 8.2d-2-2 的「另开 change 实证后清理」裁定）。
>
> **落地**：`AllInOneImportConfiguration` 的 `@Import` 由 39 项扩到 **50 项**，按类显式导入 11 个组件类。零业务类改动：不清 `@Component` / `@Service` / `@Aspect`（条件 bean 永久例外不变）、不删除（疑似死代码另开 change 不变）、不引入显式 `@Bean`（避免与扫描产生双 bean）。机制上，当前 `@ComponentScan` 仍扫 common 包，Spring 对「已被扫描注册的 non-imported 类」忽略重复 import；1d 收窄扫描后这些 import 才生效，条件语义由类级 `@ConditionalOn*` 保留。这是「显式落点」与「既有裁定」兼顾的最小路径。
>
> **验证**：全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过；Grep 实证 `@Import` 50 项、11 类构造型注解全部保留。all-in-one 启动实证（30001 空闲、Nacos 8848 在跑）：`RUN_EXIT=124`、`Started AllInOneApplication` 1、`All 5 core servers verified in dependency order` 1、`BeanCurrentlyInCreationException` 0、`NoUniqueBeanDefinitionException` 0（无双 bean）、`BindException` 0、`[CONFIG ERROR]` 0、无 ERROR 行、端口已释放。
>
> **剩余**：死代码清理按既有裁定另开 change（本批不删）；1d 收窄 `@ComponentScan` + Grep 门禁。

## 批次 8.2c-8b-1d-1 补充（用户裁定「补齐后严格收窄」，27 个类按类 @Import）

> **口径裁定**：9.1b（`tasks.md:199`）原口径「`@ComponentScan` 收窄到启动壳配置包、SHALL NOT 扫描业务包」保持不变；follow-up 登记的「必要子包白名单」折中口径不采用。分 2 批：1d-1 补齐显式落点、1d-2 收窄扫描 + Grep 门禁。
>
> **前置实测**：全库 96 个 Spring 构造型注解类，`@Import` 清单已收 50 个；未进清单 46 个归类为 14 个 JPA `@Repository`（`@EnableJpaRepositories` 独立扫描，不受收窄影响）、3 个 allinone 启动壳类（收窄后仍在扫描范围）、**29 个仍只靠 `@ComponentScan` 注册的业务类**。直接收窄会让这 29 个丢注册 → 启动失败。
>
> **落地**：`AllInOneImportConfiguration` 的 `@Import` 50 → 77 项，按类显式导入 27 个类（central 9 / common 15 / scene 3，含 6 个条件 bean），沿用 1c-B-3「不清注解、不删除、条件语义由类级注解保留」手法。3 个已有显式 `@Bean` / 启动类 `@Import` 落点的类（`BattleRewardProperties` / `RobotClientProperties` / `SceneNettyServer`）不重复导入以免双 bean。FQN 复核修正同名类误判：`CentralMiscConfiguration` 的两个管理器是 central 同名类，common 侧 `InventoryManager` / `QuestManager` 无落点、纳入补齐。
>
> **机制**：当前 `@ComponentScan` 仍扫 8 个包，Spring 对已被扫描注册的类忽略重复 import，本批 27 个 import 在 1d-2 收窄后才生效，故本批不改变运行时注册行为；这是 1c-B-3 已实证的同构机制。
>
> **门禁**：`AllInOneImportCoverageTest` 2 tests（清单覆盖 27 类 + 共 77 项、27 类保留构造型注解）。all-in-one surefire 硬编码 `skipTests=true`，按项目既有约定只作编译期/文档约束，运行期由每批启动实证兜底。
>
> **启动实证（原配置端口阻塞 + 替代验证）**：原配置 30001 启动被 `rustrover64.exe`（用户 IDE，SHALL NOT 擅自杀）占用，失败于 `BindException`；日志实证 Spring 上下文初始化完成（`Root WebApplicationContext: initialization completed`）、`APPLICATION FAILED TO START` / 循环依赖 / `NoUniqueBeanDefinitionException` / `BeanDefinitionOverrideException` 全 0，`BeanCreationException` 6 处全为 `loginNettyServer` init 里 bind 失败级联 —— 代码侧注册链未受本批补齐影响。改用 `--login.server.port=31001` 端口覆盖的替代启动实证：`Started AllInOneApplication` 1、五服按序就绪 1、各类 bean 异常 / `BindException` / ERROR 行全 0、进程持续运行 55s 且跨服心跳正常、端口释放。**局限**：端口覆盖下 `ServerHealthChecker` 按 `ServerType` 硬编码 30001 探测可能假阳性；完整原配置启动需用户释放 30001 后复跑，SHALL NOT 声称 9.2 完成。
>
> 验证：全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过、新文件全 CRLF。


## 批次 8.2c-8b-1d-2 补充（用户「释放 30001 端口后推进收窄扫描」，收窄 + 三处连锁修复）

> **口径**：沿用 9.1b 原口径「`@ComponentScan` 收窄到启动壳配置包、SHALL NOT 扫描业务包」，验收文字不改。1d-1 补齐显式落点后，本批收窄 `@ComponentScan` 为只 `"…allinone"`，Grep 实证块内业务根包 0、`@Import` 78 项。
>
> **收窄前覆盖复核**：96 个构造型注解类 = 78 项清单 + 11 个 JPA 接口（`@EnableJpaRepositories` 独立扫描）+ 3 个 allinone 启动壳类（扫描范围）+ 1 个启动类直接 `@Import` + 2 个显式 `@Bean` 落点 + 1（去重），无缺口。复核补上 1d-1 遗漏的 2 个 `@Repository`+`@Profile` 互斥实现类（`JdbcStatusRepository`/`JpaStatusRepository`，非 JPA 接口），与两个 `StatusCache` 对称按类导入。
>
> **三处收窄实证连锁修复（本批核心，静态测试零覆盖，全部由启动日志定位）**：
> 1. `developmentConfig` 双 bean：`AutoConfiguration` 是 `META-INF/spring.factories` 的 `EnableAutoConfiguration`（DeferredImport，应在 user 配置之后处理），1c-B-1 显式 `@Import` 让它提前，嵌套 `@ConditionalOnMissingBean` 兜底在 `AllInOneConfig#developmentConfig()` 注册前判定 → 误激活 → `BeanDefinitionOverrideException`。**修**：从清单移除 `AutoConfiguration.class`，回归自动装配时序（链内 3 类仍单独在清单、也仍在 spring.factories，按类名去重）。
> 2. `sceneNettyServer` 双 bean：历史兜底 `NettyServerBeans`（`@Bean`+`@ConditionalOnMissingBean` 用在普通 `@Configuration`，本就不规范）与显式 `@Import(SceneNettyServer.class)` 收窄后时序反转。**修**：删除冗余兜底类，`@Import` 收为 4 项。
> 3. `NoDialectException`：项目用 JPA（12 仓储）+ 手写 `JdbcTemplate`（SQLite），`Found 0 JDBC repository interfaces`；`JdbcRepositoriesAutoConfiguration` 收窄前靠 `@ConditionalOnBean` 时序"did not find NamedParameterJdbcOperations"侥幸抑制，收窄后 `transactionManager`+`namedParameterJdbcTemplate` 齐备 → 激活 → SQLite 无 `Dialect`。**修**：`@SpringBootApplication` 显式 `exclude` 该类（与 `RedisRepositoriesAutoConfiguration` 排除同构），把"靠扫描时序隐式抑制"变为稳定的显式架构决策。
>
> **共性结论**：收窄 `@ComponentScan` 把大量原本靠「组件扫描 + 自动配置时序」隐式协调的注册链，改为「显式 `@Import` 清单 + 自动配置」。任何依赖 `@ConditionalOnMissingBean` / DeferredImport 时序的兜底结构都会在收窄后暴露为双 bean 或误激活。这印证 8.2c-8b 前置实测「收窄会直接改变运行时注册链、`mvn test` 覆盖不到」的判断，也再次说明启动实证是本 change 不可替代的门禁。
>
> **门禁**：`AllInOneImportCoverageTest` 6 tests，含两条语义锁（`AutoConfiguration` SHALL NOT 显式导入、`JdbcRepositoriesAutoConfiguration` SHALL 被排除）。all-in-one surefire `skipTests=true`，门禁**未运行、未 testCompile**，仅编译期/文档约束，运行期由启动实证兜底，SHALL NOT 声称门禁跑绿。
>
> **启动实证**（30001 被 `rustrover64.exe`（用户 IDE）占用，改用 `--login.server.port=31001` 覆盖；收窄是否破坏注册链由 Spring 上下文刷新判定、与端口无关）：四轮收敛后 `RUN_EXIT=124`、`Started AllInOneApplication in 27.433s` 1、五服按序就绪 1、跨服心跳 6、各类 bean 异常与 `BindException` / `[CONFIG ERROR]` / ERROR 行全 0、端口释放。**局限**：端口覆盖下 `ServerHealthChecker` 按硬编码 30001 探测可能假阳性；完整原配置启动需用户释放 30001 后复跑，9.2 父项保持未勾选。
>
> 验证：全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过、3 个 Java 文件 CRLF、两个 md 纯 LF、Javadoc 时间线数字（50→77→79→78）与实际 78 条一致。9.1b 已勾选。


## 批次 8.2c-8b-1d-3 补充（用户「把登录服监听端口改成31001」，全链路端口固化）

> **背景**：8.2c-8b 启动实证期间 `127.0.0.1:30001` 反复被用户 IDE （`rustrover64.exe` / `idea64.exe`）占用，原配置 `java -jar` 一直因 `BindException` 失败，只能靠 `--login.server.port=31001` 命令行覆盖做替代验证。用户裁定「全链路一致」把登录服默认端口从 30001 固化为 31001，从根上绕开占用。
>
> **改动范围**：17 文件 28 处。监听端（all-in-one / login-server 的 `application.yml` + `LoginNettyServer @Value` 默认值）、Nacos 注册端口（`getNettyPort()` 自动跟随）、连接端（robot-client 4 处 `connectToLoginServer` 直连）、编排端（`ServerType.LOGIN_SERVER` 供 `ServerHealthChecker` 探测）、gate/central 死配置引用、以及全部文档/类注释/启动脚本的端口表。
>
> **语义边界（实证）**：`30001` 在项目里有多重角色，仅端口语义被替换。物品/道具/技能 ID （ShopCfg / HeroCfg / ItemCfg / CombineCfg）、单测 GUID/`npcTypeId`/`thenReturn(30001L)`、proto 消息枚举 `eMsg_AskNickNameMailListReq=30001`、C++ 侧 `GSID`/区服索引/数学表，以及本 change 记录「30001 被 IDE 占用」的 21 条历史叙事，全部保留。全库 Grep 复核残留 30001 无非端口语义遗漏。C++ 侧 30001 是 GSID 而非登录端口，本次纯运维端口调整，不改 C++ 契约、不触发移植文档沉淀、不改任何 spec capability。
>
> **一致性要点**：`NacosAwareConnector` 注册的端口取自 `getNettyPort()`，与监听值自动一致；服务器间（gate/central 连 login）走 Nacos 发现而非静态 `xxx.server.login.port`（死配置同步改值仅为一致性）；robot-client 压测直连登录服是活的静态端口，必须同步；`ServerType` 端口供健康巡检探测，不同步会造成探测 30001 的假阳性/假阴性。这四类角色缺一不可，故按「全链路一致」而非「只改监听一处」。
>
> **原配置启动实证（关键，无命令行覆盖）**：jar 内 `login.server.port: 31001` 生效；`30001` 仍被 `idea64.exe` 占用、`31001` 空闲。`RUN_EXIT=124`、`Starting LoginServer on port: 31001` 1（30001 为 0）、`Started AllInOneApplication in 36.731s` 1、五服按序就绪 1、`Server ready in startup order: login (port 31001)`（编排同步生效）、跨服心跳 6、各类 bean 异常 / `BindException` / `[CONFIG ERROR]` / ERROR 行全 0、端口释放。9.2 的「端口就绪」障碍闭环；仪表盘可用性与缺 Nacos 显式失败仍未验证，9.2 父项保持未勾选。
>
> 验证：全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过；CODEBUDDY.md 纯 LF、其余 16 文件 CRLF 均保持。


## 批次 8.2c-8b-web-remove 补充（用户「不需要 Spring Boot 运维这一套」，反向收敛删 Servlet/Tomcat）

> **背景**：用户质疑「仪表盘是什么 / 为什么有 Tomcat，不都是 TCP 吗」。实证确认：业务通信（客户端↔Gate、服务器间）100% 走 Netty TCP + protobuf；`spring-web`/`spring-webmvc`/Tomcat 的唯一来源是 `spring-boot-starter-web`，全库 Java 零 servlet/web/http import；`orchestration-dashboard.html` 是未接线的死模板（调 `/api/system/overview` 等 3 个接口无 Controller 实现、无模板引擎、无任何 Java 引用）；各 yml 里的 `health:` 是业务自定义探活配置而非 actuator。用户裁定「彻底删依赖 + 全清」。
>
> **落地**：删 `spring-boot-starter-web`（8 个 pom 共 8 处 + root `dependencyManagement`）与 `spring-boot-starter-actuator`（all-in-one + root），共 10 个依赖块；清 9 处 yml 顶层 HTTP `server.port`/`servlet`/`context-path` 段与 scene dev 的 actuator `management` 空配；删死仪表盘 html；同步 CODEBUDDY/README/all-in-one README/启动脚本/phase4 文档的 HTTP 端口描述。严格保留各模块 Netty 业务端口、业务 `health:` 配置、scene dev 的 `server.single-process/modules` 段。
>
> **编译缺口与修复**：删 web 断掉 `starter-json` 传递的 `jackson-datatype-jsr310`，`central-server/RedisConfig:43` 的 `JavaTimeModule` 编译失败。`jackson-databind` 各模块本就显式依赖，故只在 central-server 补一个 `jackson-datatype-jsr310`（版本由 `spring-boot-dependencies` BOM 管理）。这是数据序列化依赖，不属于要移除的运维层，SHALL NOT 删 RedisConfig 代码。
>
> **依赖形态**：`spring-webmvc` / `servlet-api` / `tomcat-embed-*` / `starter-web` / `actuator` 全部归零；`spring-web` 仍由 `spring-boot-starter-security → spring-security-web` 传递保留，但缺少 `DispatcherServlet` 与 `ConfigurableWebApplicationContext`，Spring Boot `WebApplicationType.deduceFromClasspath()` 判为 **NONE** —— 不创建 Servlet 容器、不开 HTTP 端口。启动事件（`ApplicationReadyEvent` / `ApplicationContextInitializedEvent`）是通用 Spring 事件，非 Web 应用照常发布，all-in-one 编排与 Nacos 注册不受影响。
>
> **原配置启动实证（无任何覆盖参数）**：`RUN_EXIT=124`；上下文为 `AnnotationConfigApplicationContext`（非 `ServletWebServerApplicationContext`）；`DispatcherServletAutoConfiguration: @ConditionalOnClass did not find required class`；`Tomcat started/initialized` 0（3 处 `Tomcat` 均为 `DataSourceConfiguration.Tomcat` 等条件评估类名）；`Started AllInOneApplication in 32.439s` 1、五服按序就绪 1、五服 Netty 端口全部 `Starting`、`Server ready in startup order: login (port 31001)`、Nacos 5 个实例 `Registered service instance` 成功、跨服心跳 6、servlet 缺类 0、各类 bean 异常 / `BindException` / `[CONFIG ERROR]` / ERROR 行全 0、端口释放。9.2 原「仪表盘可用」验收项随删除失效，改为「非 Web 应用启动 + 无 Tomcat」并已由本实证覆盖；缺 Nacos 显式失败仍未验证，9.2 父项保持未勾选。
>
> **范围边界**：`docs/QUICK_START_GUIDE.md` / `docs/cppToJava/phase2.3/*` / `docs/DEPLOYMENT.md` 等历史归档文档里的 `curl .../api/*`、REST Controller、Tomcat 调优描述是项目从未实现过的早期脚手架遗留，属更早的过时债。本批按「聚焦当前权威文档」原则不改动，登记 tasks follow-up 另开 change 处理，不静默放过。
>
> 验证：全量 `mvn clean test` / `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS、`openspec validate --strict` 通过、`git diff --check` 通过；CODEBUDDY.md 纯 LF、其余 CRLF 均保持。本改动为纯工程架构收敛，不涉及 C++ 语义移植，不触发移植文档沉淀规则、不改任何 spec capability。


## 批次 9.2-accept-1 补充（用户「执行9.2注册中心缺失降级验收」）

> **验收口径**：9.2 要求「按 dev-all-in-one 启动，确认 Nacos 注册时序（bind 成功后注册、携带 tcpReady=true）；启动日志无 [CONFIG ERROR]、五个端口就绪；缺 Nacos 时显式失败而非静默降级」。本轮纯验收、零代码改动。
>
> **代码路径**：`NacosAwareConnector` 连接侧确实是「静默等待」设计 —— `initializeWithNacos` 的 `catch(Exception)` 只打 ERROR、`getHealthyInstances` 空只打 INFO 「will wait for subscribe updates」，`nacosEnabled=false` 才抛 `IllegalStateException`。但 `VirtualThreadNettyServer.registerToNacos:337` 在 TCP bind 成功后同步调 `NacosServiceRegistry.register → namingService.registerInstance`，异常被包装为 `RuntimeException("Failed to register ... to Nacos")` 抛出，经 `ServerStateManager.initialize` 冒泡到 `SpringApplication.run`，`AllInOneApplication.main` 捕获后 `System.exit(1)`。因此**整体是显式失败，不是静默降级**。
>
> **场景 A · 注册中心服务不可达**（不停止现有 Nacos 实例，仅用 `--spring.cloud.nacos.discovery.server-addr=127.0.0.1:18848` 指向无监听端口）：`RUN_EXIT=1`、`Started AllInOneApplication` 0、五服按序就绪 0；仅第一个 LoginServer `Starting ... on port: 31001` 后失败，根因链 `NacosException: Client not connected, current status:STARTING` → `Failed to register LoginServer to Nacos` → `Failed to start LoginServer` → `BeanCreationException(loginNettyServer)` → `Application run failed` → `Failed to start All-in-One Server Application` → `System.exit(1)`；`Registered service instance` 0、`[CONFIG ERROR]` 0。不存在「五服端口全起来、服务空转」的降级形态（只 bind 了 1 个端口）。
>
> **场景 B · 配置关闭**（`--spring.cloud.nacos.discovery.enabled=false`，补测覆盖 9.2 的另一种解读）：`RUN_EXIT=1`、`IllegalStateException: Nacos discovery is disabled, but this project requires Nacos in all environments` 2 处、`Started` 0。两种「缺 Nacos」解读均显式失败。
>
> **正常场景注册时序**（沿用 8.2c-8b-web-remove 启动日志）：`Starting LoginServer on port: 31001`(34.470) → `started successfully`(34.604) → `Registered service instance: serviceName=login-server`(34.992) —— 先 bind 成功后注册。`tcpReady=true` 在 `VirtualThreadNettyServer:330` 写入元数据、`NacosAwareConnector:207` 以 `"true".equals(metadata.get("tcpReady"))` 严格过滤，连接方只连就绪实例。5 个 `Server ready in startup order`、`[CONFIG ERROR]` 0、五服 Netty 端口就绪。
>
> **结论与范围**：9.2 全部口径通过，父项勾选。按用户裁定「只勾 9.2」，9.1 父项（9.1a/9.1b 两子批已完成但父项未勾的状态不一致）、9.3、批次 8 父项、以及 follow-up 里「此前不得声称批次 8 或批次 9 整体完成」的声明，SHALL 留到归档前收口批次统一核对，本轮不擅自扩大范围、不静默放过。
>
> 验证方式：全为运行日志实证（`/tmp/nacos_missing_run.log`、`/tmp/nacos_disabled_run.log`、`/tmp/webrm_run.log`），无代码改动、无需重跑 mvn；openspec validate --strict 与 git diff --check 随文档提交校验。


## 归档前状态收口补充（用户「继续」，9.2-accept-2）

> 本轮为**纯状态收口**，不改生产代码。用户裁定「父项状态收口（本轮只做一块）」+ 「fix-hero 全库 validate 缺口保持现状仅登记」。逐项 Grep 实证 16 个未勾选项后分三类：勾选 7 个子批已完成的滞后父项（8.2b / 8.2c / 8.2c-8 / 8.2c-8b / 8.2d-2-4 / 9.1 / 9.3）并订正其「父项保持未勾选」矛盾措辞；5 个保留 `[ ]`（8.2 / 8.2d / 8.2d-2 / 8.2d-2-2 / 8.2d-3，剩余为 common 死代码与 `TcpSession*` 契约，按既有裁定另开 change）；10.1~10.4 归档动作不动。
>
> **归档阻塞点（如实登记，不静默放过）**：① 全库 `openspec validate --changes` = 14 通过 / 1 失败，唯一失败 `fix-hero-auto-attack-and-relive` 的 spec MODIFIED 块漏 scenario，属另一活动 change，follow-up 早已裁定「本 change 未修改、处理前不得声称全库校验通过」，本轮按用户裁定保持现状，故 10.2 保持未勾选；② 批次 8 因 8.2d 系列另开 change 的剩余不得声称整体完成；③ 归档（`openspec archive` + 同步主 spec）按 follow-up 由用户决定，本轮不执行。
>
> **文本订正**：delta spec 实测 9 个（非 8），同步修正 10.2 与 follow-up 归档核对条款；follow-up 第 259 行关于 9.1b/9.2/9.3「保持未勾选」、8.2c-8b「顺延」的过时声明按实证收敛。本 change 自身 `validate --strict` valid、`openspec status` 4/4 artifacts complete。


## 10.3 移植结论回写补充（用户「继续」，派 doc-syncer + 主 agent 复核）

> **适用性**：`.codebuddy/rules/移植文档沉淀规则.md` 第 1 节「proposal/design 引用 `cpp_lastwar` 源码行号即适用」。本 change `design.md` 含 17 处 C++ 行号、`### C++ 线程模型对照` 章节、D7.1~D7.4 六服入口复核（只有 SceneServer 是 N+1，其余 5 服单主线程 `while(true){Update();Sleep(1);}`，心跳逐服不同）；既有 details「战斗状态线程归属」只覆盖战斗内 N+1/零同步原语，本 change 的跨六服对照 + 全局 actor + 编译期 DI 图是互补新主题，回写有真实缺口。
>
> **按规则 2 派 `doc-syncer` 产出、主 agent 复核 4 文件**：新增 `details/01-消息与线程模型-六服入口线程模型对照与全局actor收敛.md`（291 行、12 章、59 处绝对路径 C++ 引用、10 条【待确认】）；00 索引 01 章节追加登记；`08-Java迁移代码对照表.md` 末尾 §24 三态对照；`01-C++消息与线程模型.md` 末尾 §7。复核：`git status` 仅 4 文档、3 既有文件 diff 删除行全空（只增不覆盖 +58 行）、4 文件行尾逐一实测不变、C++ 行号抽样只读实证（`CSKernel_MainThread.cpp:17` / `GSKernel_MainThread.cpp:12-16`）吻合、无 Java/C++/openspec 越界；doc-syncer 未归档/未 commit/未改 Java，C++ 全程只读。
>
> **2 个越界发现按「只增不改」登记 follow-up 另开 change**：（a）既有 details「战斗状态线程归属」的 `SSWorkThreadMgr.cpp` 行号与 D7.1 不一致（疑原件行号漂移）；（b）08 对照表 §4~§12 标题重复两遍。SHALL NOT 静默放过、SHALL NOT 覆盖既有文档。
>
> **状态**：10.3 勾选、10.3-accept 登记；10.1 / 10.2（全库 validate 被 fix-hero 缺口阻塞）/ 10.4（提交后状态）保持未勾选；归档未执行。本改动纯文档回写，不涉及 C++ 语义变更、不改 spec capability。


## 10.1 / 10.2 集成验证补充（用户「跑全量回归并核对九个增量规范」）

> **10.1 全量回归**：export JDK21 后 `mvn clean install -DskipTests` 与 `mvn test` 各 10 模块 BUILD SUCCESS（exit 0）；7 个有测试模块合计 **1453 tests / 0 failures / 0 errors**（common 96 / scene 1133 / robot 18 / login 14 / central 160 / balance 14 / gate 18，common 1 skipped 为已知 `@Disabled` 的 `TcpSession*` 契约待办）；BUILD FAILURE / `[ERROR]` / 非 0 失败计数全 0。tasks 10.1 原文「九模块」为过时措辞，实测 reactor 为 10 模块，已订正。
>
> **10.2 九个 delta spec 核对**：9 个 capability、5 ADDED / 4 MODIFIED / 1 REMOVED 段（`scene-config-spring-beans` 同时含 REMOVED + MODIFIED）。5 个纯 ADDED 无主 spec（新增 capability）；4 个有主 spec 的 MODIFIED 共 9 条 requirement 全部存在、主 spec 已有 scenario 名全部被覆盖（无 missing），4 条 REMOVED 目标全部存在（无悬空引用）—— 承接 82235677 修复 `fix-hero` 缺口的教训，按「scenario 名精确集合」逐条系统比对。delta 比主 spec 多出的 scenario 为合法补充（`battle-thread-ownership` 按地图共享缓存、`scene-config-spring-beans` 文案不变、`virtual-thread-usage` 全局线程异常不静默 / 关闭路径），与实现一致、无语义冲突。
>
> **验证汇总**：`openspec validate --changes` 15 passed / 0 failed、本 change `--strict` valid、`openspec status` 4/4 artifacts complete。10.1 / 10.2 勾选；10.3 已勾选、10.4 保持未勾选（提交后状态）；批次 8 因 8.2d 系列另开 change 的剩余不声称整体完成；归档由用户决定、本轮未执行。本轮零代码改动。


## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | 只做一件事（SRP） | **触及并满足**：全局 actor 只做注册表/建战/销毁/路由；心跳系统只做阶段推进；缓存类各管一类数据；进程级 `@Service` 不再兼做单场状态机 |
| 2 | 扩展而非修改（OCP） | **触及并满足**：新增 `SceneGlobalActorRuntime`、`BattleHeartbeatTickSystem`、`*HandlerModule`，不修改既有分发契约；A5 唯一归属判定保持不变 |
| 3 | 子类可替换父类（LSP） | **不涉及**：本 change 不新增继承层次，仅 `GuideBattleSession` 等既有子类保持不变 |
| 4 | 依赖接口而非实现（DIP） | **触及并满足**：D4 全部改为构造器注入窄接口 / 编译期绑定；`compile-time-di-graph` 要求依赖缺失即构建失败 |
| 5 | 接口精简（ISP） | **触及并满足**：`battle/layer` 四个契约仍为空标记接口；新增 `Process*` / `TcpSession*` 两套共 8 个空标记接口（D8），三套作用域互斥；全局线程类按 `ProcessController` 归属，SHALL NOT 实现 `InBattle*`，避免问题 1 的语义污染 |
| 6 | 无跨层访问（LoD） | **触及并满足**：全局线程不持有战斗状态引用，只经 command；战斗级 service 仍经 `BattleContextView` 等窄接口 |
| 7 | 组合优于继承（CARP） | **满足**：图以组合装配，无新增继承 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | **触及并满足**：仅新增 phase tick 单行委托与销毁回调投递；业务状态容器与算法全部下沉 |
| 9 | 无 `static INSTANCE` / `getInstance()` / 桥接入口（A2） | **有意偏离（范围已收窄），已获用户决定**：A2 与 `config.yaml rules.design` 当前要求「进程级单例只由 Spring 容器持有 / singletons must be Spring beans」。本 change 把**业务单例**改由编译期 DI 图持有，但**保留 Spring Boot 启动壳**以复用其 Nacos 封装与配置加载；不引入手写单例、`getInstance()`、容器反查或第二套入口，壳不持有业务 bean，A2「单一入口、生命周期可观测」意图仍满足。规则文本同步修订列为批次 0（改口径，不整体禁用启动壳注解），见 D4 清单；未修订前评审会判违规，故该批 SHALL 先于代码批次完成 |
| 10 | 虚拟线程走 `VirtualExecutors`、带业务名与异常兜底（A3） | **触及并满足（框架例外）**：全局 actor 与 `BattleActorRuntime` 同属长期虚拟线程，按 `virtual-thread-usage` delta 加入框架例外清单；SHALL 显式命名、任务体 `try/catch` 记业务日志、持有方提供关闭路径（Spring Boot 壳销毁时经 `@PreDestroy` 调用图入口 shutdown） |
| 11 | 无静态兜底 / 静默降级（A4） | **触及并满足**：保留 Spring Cloud Alibaba Nacos 客户端封装以简化开发，但注册仍按「bind 成功后注册、携带 `tcpReady=true`、缺依赖显式失败」，SHALL NOT 加静态 host/port 兜底或静默降级；配置加载仍走 `application*.yml` / profile |
| 12 | 路由唯一归属、歧义报错（A5） | **触及并满足**：`MessageHandlerScanner` 改显式集合后，`(namespace, msgId)` 唯一归属判定与歧义报错语义不变 |
| 13 | 完整复刻 C++、不抄死代码（A6） | **触及并满足**：D1/D2 对齐 C++ 主线程 + actor 100ms 心跳 + 删战斗回调队列；`EnhancedBattleSessionManager` 的引导预留方法无生产调用点，按 D6 不保留；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 规则（A7） | **不涉及**：不改 objGuid / objIdx / effectId 分配 |
| 15 | 线格式契约（A8） | **不涉及**：不改协议、msgpack 版本、两种线格式 |
| 16 | 外部源码只读（A9） | **满足**：仅以绝对路径引用 `cpp_lastwar` / `unity_lastwar` 作语义对照，不写入 |

## Open Questions

- 全局 actor 命令队列的容量上限与满队列策略的确切数值（不影响 specs / 方案 / 批次结构，可在批次 1 定向压测后定值）。
- 各服 C++ 原件线程模型的最终复核结论（批次 7 开工前完成；若与 SceneServer 的 N+1 不同，仅调整该服批次的命令路由细节，不改变本 change 的 spec 与总体方案）。

## Workflow follow-up

- 全部批次完成后按 `移植文档沉淀规则.md` 派 `doc-syncer` 回写 `SceneServerAnalysis`，主 agent 复核后提交。
- `openspec validate --changes` 通过后归档并同步主 spec，归档动作与最后一批文档改动同一批 commit。
- 所有 commit 仅本地，不 push。
