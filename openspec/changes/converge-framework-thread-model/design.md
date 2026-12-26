# Design

## Context

`close-thread-ownership-baseline-governance` 归档时把 16 条「可销项」订正为规则 3 第 1 类框架合法边界，条数保持 32，并在 D4 / §7 登记收敛改写为后续独立 change。实测（2026-12-26）：

| 组 | 文件 | 并发 API | 线程来源 |
|---|---|---|---|
| common 9 | `ServerConnectionManager` | AtomicBoolean,AtomicLong,ConcurrentHashMap,CopyOnWriteArrayList,volatile | Netty 连接虚拟线程、Nacos 订阅回调、心跳调度线程（62 个引用方） |
| common 9 | `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `NacosAwareConnector` | AtomicLong,ConcurrentHashMap,synchronized,AtomicBoolean | 连接建立/关闭、注册、心跳 |
| common 9 | `InMemoryGateTokenService` / `NacosServiceDiscovery` / `CaffeineCacheService` / `SerializerFactory` / `RedisStore` | ConcurrentHashMap,CopyOnWriteArrayList,synchronized,volatile | 跨实例静态共享、订阅回调、多 battle 读、DCL 单例 |
| robot 7 | `NettyRobotClient` | 5 类 API、13 个 volatile 字段 | 连接线程写、发送线程/巡检/统计线程读 |
| robot 7 | `NacosServiceWatcher` / `RobotClientManager` / `RobotClient` / `RobotPlayer` / `ReconnectFlagAllocator` / `RobotReconnectTask` | synchronized+notifyAll,AtomicBoolean,AtomicLong,ConcurrentHashMap,volatile | 定时调度器 / 重连 / 每机器人 5s 心跳循环 |

`check_thread_ownership_no_lock.py` 的 `scan()` 按 `code_hits` 判定：文件若不再命中登记的 API，条目即报 `STALE` 强制销项；31 处语义锁断言 `32, "线程归属基线"`，`ThreadOwnershipBaselineClosureContractTest` 另断言 32 条 reason 全为框架合法边界。

## Goals / Non-Goals

**Goals**：三类执行器与 Netty/Nacos 回调写收口到单 owner 命令通道；16 文件零并发保护；基线按 STALE 逐批销项；语义锁与门禁计数同步；全 14 步与全库测试保持绿。

**Non-Goals**：不改消息 ID / 线格式 / 5 个 `.proto`；不改 `ProcessGlobalActorRuntime` / `ProcessGlobalInbox` 等既有框架 command 通道骨架的合法性；不扩基线条目；不给 `VirtualExecutors` 引入新用法。

## Decisions

### D1 复用既有具名命令骨架，不新建并发结构

沿用 `ProcessGlobalActorRuntime.submit(ThreadDispatchRoute, ProcessGlobalCommand)` 与具名 `*Command` 类（H2 禁 lambda），把跨线程写改为投递命令，命令体在 owner 线程内逐字执行原逻辑。SHALL NOT 新增任何带并发 API 的文件，否则会触发规则 4「不扩基线」。

### D2 单 owner 论证优先于加命令通道

按规则 5：装配期写完、运行期单线程读写的状态 SHALL 直接降级为普通字段，只在注释写明时序边界（沿用批 O 的 D2）。只有实测存在真实越界写时才引入命令。

### D3 结果回传沿用 `TickCountQueryCommand` 回调形态

同步返回值 SHALL 改为「命令体在 owner 线程内读取后经窄 `Consumer` 回调发布不可变值」，SHALL NOT 用 `CompletableFuture` / `CountDownLatch` 在业务文件里等待（仍属并发 API）。

### D4 分批顺序

robot 小类组 → common 小类组 → common Netty/框架组 → robot 大类组，每批独立跑第 3 步门禁、定向测试、单独本地 commit（不 push）。

### D5 Risks / Trade-offs

- **同步 API 变回调**：`ServerConnectionManager` 62 个引用方中同步返回的方法（如 `getChannels` / `isConnected` / `connectToServer`）改为回调形态会波及 8 个模块，SHALL 在 impact 与归档说明显式标注，SHALL NOT 静默改契约。
- **时序**：Netty 连接建立回调由就地写改为命令体写，连接可用时点多一次命令队列往返；`owns()` 判定与消息 ID 不变。
- **不是「全库已零锁」**：其余 16 条框架 command 通道 / 生命周期条目仍合法登记，规则 5 禁令继续有效。

### D6 `ServerConnectionManager` 回调链论证（2026-12-26 实证）

#### D6.1 精确调用面（按 receiver 类型实证，非粗粒度方法名 grep）

`ServerConnectionManager` 的 24 个对外 API 中，**零生产调用点**的有 10 个
（`connectToServer` / `getChannels` / `getConnectionStatus` / `hasActiveConnection` / `isConnected` /
`establishConnection` / `removeClientConnection` / `registerWithCentralServer` /
`unregisterFromCentralServer` / `handleDisconnection` 的外部形式），其中 `getServerMessageHandlerCount`
仅 2 个测试调用。真正需要裁定的只有 10 个生产调用点：

| API | 生产调用点（文件:行） | 结果消费 | 所在 owner 线程 |
|---|---|---|---|
| `trySendMsg` | central `GuideBattleSettlementService:189`、`AskUserGoHallService:80` | 仅 `LOGGER.warn` | central 全局 actor（handler 命令体） |
| `trySendMsg` | central `GuideBattleCreationService:291` | `legacyOk` 决定 `battleInfo.clear(1)` / `sendAskRet` / 登记战斗快照 | central 全局 actor |
| `trySendMsg` | central `MatchmakingService:548` | `legacyOk` 决定 `rollbackPlayersToLobby` / `registerBattleSnapshot` | central 全局 actor（periodicTask） |
| `trySendMsg` | scene `BattleService:716`、`BattleSyncAllBattleInfoService:69`、`BattleMessageService:210` | 日志；后两者另有 `boolean` 返回值 | battle actor / 连接器 owner / 入站连接线程 |
| `hasServerConfig` | central `MatchmakingService:334` | `false` → 限频 warn + `return false`；`true` → 后续整段 `createBattle` | central 全局 actor |
| `hasServerConfig` | scene `SceneCfgSyncService:121` | `false` → 不发 AskRegiste；`true` → 构造并 `sendMsg` | scene 全局 actor |
| `getConnection` | central `MatchmakingService:614` | `SceneServerIdentity.readSsid(channel)` → `ssId` | central 全局 actor |
| `sendMsg` | gate 5 处 / scene 2 处（void） | 无返回值 | 会话虚拟线程 / 入站连接线程 |
| `registerServerConfig` / `startHeartbeat` / `stopHeartbeat` / `shutdownAll` / `destroy` | `NacosAwareConnector` 与 3 个 bootstrap（void） | 无返回值 | 订阅回调 / 关闭线程 |

`registerServerMessageHandler`（gate / scene 共 2 处）只在**装配期**写入 `serverMessageHandlers`，
运行期只读 → 按 D2 直接降级为 `HashMap`，`getServerMessageHandlerCount` 保持同步，
`ServerConnectionManagerIsolationTest` / `ServerMessageRoutingTest` 零改动。这是本论证减少回归面的关键判定。

#### D6.2 否决方案 A：以「所属模块的全局 actor」作为状态 owner

直觉上每个连接管理器实例按角色由模块工厂创建（`*ConnectionManagerConfig`），可把状态挂到
central / scene / gate 各自的全局 actor，从而让 `MatchmakingService` 等调用方与状态同 owner、
同步 API 全部保留、无需回调。**实证否决**：调用面并不集中在模块全局 actor 上——
scene 侧 `BattleService` 在每场战斗的 `BattleActorRuntime`，`BattleSyncAllBattleInfoService.reportToCentral()`
经 `SceneServerConnector.onConnected` → 子批 3a 的 `ConnectedHookCommand` 落在
`vt-nacos-connector-state-` owner，`BattleMessageService` 在入站连接线程；
gate 侧 5 处 `sendMsg` 在会话虚拟线程 / 入站连接线程。
按规则 5「同一 owner 线程内的调用 SHALL 直接调用业务方法，SHALL NOT 经命令通道绕行」，
若把状态挂模块全局 actor，这些点反而全部变成新的跨线程读写，须逐个改命令，回归面不减反增。
故**唯一可行路径**是 D6.3 的独立 owner + 回调 + 回投。

#### D6.3 采纳方案 B：独立 owner + 「命令 → 回调 → 命令回投」

**owner**：每实例一个 `ProcessStateChannel`（`vt-<role>-conn-state-`，复用子批 2b 的窄接口与
`ProcessGlobalActorRuntime` 骨架，SHALL NOT 新建并发结构）。状态全部降为普通 `HashMap` /
`boolean` / `long`；`startHeartbeat` 的 `ScheduledFuture`、`heartbeatStarted` 亦在 owner 线程内读写。
跨线程写来源（Netty 连接回调 / 心跳调度 / Nacos 订阅回调）经具名 `*Command` 投递，
命令体在 owner 线程内逐字执行原逻辑（D1）。

**回调**：同步返回 API 按 D3 改为 `Consumer<Boolean>` / `Consumer<Channel>` /
`Consumer<Map<...>>` 回调；命令体在 owner 线程内读状态后发布**不可变值或快照**
（`List.copyOf` / `Map.copyOf`），SHALL NOT 用 `CompletableFuture` / `CountDownLatch` 等待。

**回投（本论证的核心结论）**：回调在**连接状态 owner 线程**上执行，而决策型分支要写
central / scene 的业务状态（`battleManager`、`battleInfo`、`matchPlayers`、`registered`）。
回调 SHALL NOT 就地写这些状态（会形成新的越界写）；SHALL 把后续动作包成具名命令，
经**现成的进程级窄接口**回投到原 owner actor：

| 回投目标 | 现成骨架 | 方向 | 先例 |
|---|---|---|---|
| central 全局 actor | `DispatchCommandSink` + `ActorCommandSink` + `RunnableCommand`（`CentralRuntimeBootstrap` 已注入 10+ handler） | `TCP_SESSION_TO_PROCESS` | `CentralActorExecutor.execute`、`AskUserGoHallHandler` |
| scene 全局 actor | `GlobalActorCommandSink`（`SceneGlobalActorRuntime` 实现） | `TCP_SESSION_TO_PROCESS` | `SceneCfgSyncService.setGlobalActor` / `submitTryRegister` |
| process 作用域内 actor→actor | `PROCESS_TO_IO`（`io` 归一为 `process`） | `PROCESS_TO_IO` | balance `ServiceRefreshListener`：Nacos 回调线程经 `commandSink.submit(PROCESS_TO_IO, new RefreshServersCommand(...))` 把结果动作回投到业务 actor |

`ServiceRefreshListener` 已实证「回调 → 具名命令 → 业务 actor」是本仓库既有范式，
本轮 SHALL 复用而非新造全局结构。`ThreadDispatchRoute` **不新增 `PROCESS_TO_PROCESS`**：
`ThreadDispatchRouteContractTest` 锁定 5 个作用域对（`assertEquals(5, values().length)`），
新增枚举值属 P5 结构变更且会破坏方向语义锁；process→process 回投按 `PROCESS_TO_IO` 的
`io`→`process` 别名归一表达，与 `check_cross_thread_dispatch.py` 的 `ROUTE_COMPAT` 相容。

#### D6.4 三条链逐条裁定

1. **A 类·纯日志（6 处 `trySendMsg`）**：统一用 `SendResultLogCallback implements Consumer<Boolean>`
   （持 `Logger` + 成功/失败模板 + 参数），**零回投**；日志框架本身线程安全。
   `BattleSyncAllBattleInfoService.reportToCentral()` 由 `boolean` 改 `void`（调用方
   `SceneServerConnector.onConnected` 忽略返回值），2 个测试改 `doAnswer` 触发回调。
2. **B 类·决策型（2 处 `trySendMsg`）**：回调持有 `DispatchCommandSink`，
   把「`legacyOk` 之后的整段成功/失败分支」拆成具名 `XxxCreateBattleResultCommand` 回投
   central 全局 actor；`MatchmakingService` / `GuideBattleCreationService` 由
   `CentralRuntimeBootstrap` 在 `configure` 阶段显式注入 `DispatchCommandSink`
   （与 handler 注入同一处，SHALL NOT 用静态反查）。
   失败分支的 `rollbackPlayersToLobby` / `battleInfo.clear(1)` / `sendAskRet` 全部回到原 owner 执行。
3. **C 类·查询（3 处）**：
   - `MatchmakingService.createBattle` 的 `hasServerConfig`：`createBattle` 后半段拆成具名
     `CreateBattleReadyCommand` 回投 central actor，`false` 分支的限频 `lastSceneNotReadyLogMs`
     也在该 actor 上写。
   - `MatchmakingService.selectedSceneSsId` 的 `getConnection`：改为
     `queryConnection(..., Consumer<Channel>)`，回调把 `readSsid` 结果作为不可变 `Integer`
     经回投命令交给 `registerBattleSnapshot`，SHALL NOT 把 `Channel` 跨作用域长期持有。
   - `SceneCfgSyncService.tryRegisterInOwnerThread` 的 `hasServerConfig`：改为
     `queryServerConfig(..., Consumer<Boolean>)`，回调经 `GlobalActorCommandSink` 回投
     `SceneCfgSyncRegisterCommand` 到 scene actor，在 `registered` 判定后构造并 `sendMsg` AskRegiste
     （与子批 3b 回退前已验证的形态一致）。

**时序等价性**：原同步调用立即返回，命令化后多一次队列往返（D5 已登记）；
回滚/错误码由「同步立即」变为「回投后稍后」，但两条队列都是有界 `ArrayBlockingQueue`
（`ProcessGlobalInbox`）且无阻塞等待，顺序由各自 owner 串行保证，与 C++ 单主线程语义一致，
不构成死锁或循环依赖。`submit` 返回 false（队列满 / 未运行）时 SHALL 记录业务日志，
SHALL NOT 静默丢弃。

#### D6.5 回归面与验收判据

- **测试**：10 个测试文件用 `when(connectionManager.trySendMsg(...)).thenReturn(...)`，
  改 void + 回调后统一用 `doAnswer` 触发 `Consumer<Boolean>`、`verify` 增加 `any()`；
  `hasServerConfig` 3 个测试文件同样改 `doAnswer`；`SceneCfgSyncServiceTest` 的
  `invokeTryRegister` 需注入即时执行回投命令的 `GlobalActorCommandSink` mock。
  `ServerConnectionManagerIsolationTest` / `ServerMessageRoutingTest` 因 D6.1 的装配期判定零改动。
- **门禁/语义锁**：销 1 条基线（19 → 18），同步 18 个文件共 31 处 `19, "线程归属基线"` 断言、
  `ThreadOwnershipBaselineClosureContractTest` 的 `assertEquals(19, entries, ...)` 与
  `@DisplayName("S1 19 条基线 ...")`；第 13 步新增的 `commandSink.submit` / `commandSink.accept`
  投递点 SHALL 声明单一 `ThreadDispatchRoute` 且方向相容（否则 `ROUTE_UNDECLARED` /
  `ROUTE_DUPLICATE` 阻断）。
- **源码语义锁**：`HealthCheckLogLevelContractTest`、`NoContainerLifecycleAnnotationsTest`、
  `MinorModuleOwnershipDemotionContractTest`、`CommonStartupRegistryDemotionContractTest` 等
  对 `VirtualThreadNettyServer` / `GateNettyServer` / `SceneCfgSyncService` 的字符串断言需在
  实施后逐条核对，SHALL NOT 为过门禁而放宽断言。
- **验收**：`check_all.py` 14 步 exit=0、`./mvnw -q test` 全库通过、
  第 3 步 `allowlist=18 used=18 stale=0`、第 13 步 `violations=0`；
  逐链跑 `-Dtest=` 定向测试（central 建战链、scene 配置握手链、gate 转发链）后再合并本地 commit。

`NacosServiceWatcher.awaitTcpReady` 的 tick 驱动化与 `NettyRobotClient` 的 13 volatile 收敛
属同类「回调链 + 启动时序」论证，但回投目标分别是 robot 全局 actor 与每机器人心跳 owner，
SHALL 在子批 4 单独论证，SHALL NOT 与 D6 混在同一批。

### D7 robot 大类组回调链论证（2026-12-26 实证）

#### D7.1 精确调用面

`NacosServiceWatcher`（216 行，命中 `ConcurrentHashMap` x2 / `volatile` / `synchronized` /
`.wait()` / `.notifyAll()`）：
- `readyInstances` 由 Nacos 订阅回调线程（现为 `NacosServiceDiscovery` 的发现状态 owner 经
  `DispatchInstancesCommand` → `InstanceUpdateListener`）写，启动线程读。
- `awaitTcpReady(serviceName, timeoutMs)` 在 `RobotClientManager.initialize()` 的**启动线程**上
  阻塞等待，`onInstancesUpdate` 用 `synchronized(lock) + notifyAll` 唤醒；`serviceLocks` 是
  `ConcurrentHashMap<String, Object>`。这是真实的 wait/notify 跨线程边界，不能用降级容器绕过。
- 4 个同步 getter（`getLoginServerHost/Port`、`getGateServerHost/Port`）只在
  `RobotClientManager.updateServerAddresses()` 一处被消费，结果写入 `properties` 配置值对象。
- `start()` / `stop()` 由 `RobotClientManager.initialize()` / 关闭链路调用。

`NettyRobotClient`（1001 行，13 个 `volatile` + 9 个 `Atomic*` + `ConcurrentHashMap` +
`CopyOnWriteArrayList`，70 个方法）：状态来源实测分四类——
Netty 连接回调（`onChannelActive/Read/Inactive/Exception`）、`asyncExecutor` 的
`RobotHeartbeatTask`（5s `Thread.sleep` 循环 `runHeartbeatLoop`）、3 个 flow 任务
（`MatchmakingFlowTask` / `BattlePrepFlowTask` / `BattleSceneFlowTask`）、
会话虚拟线程上的消息 handler（`handleAskRet` 等）。
`RobotClient.connect()` 用 `connectToLoginServer(...).get()` 在装配期阻塞等待，属框架 I/O 边界。

#### D7.2 采纳方案：以 `RobotGlobalActorRuntime` 为唯一 owner

子批 1 已把 `RobotClientManager` 的 30/60/30s 定时、异步重连、初始连接三类执行器收敛为
`RobotGlobalActorRuntime` 的 50ms tick 驱动（`registerPeriodicTask`），并明确「长期
`Thread.sleep` 循环 SHALL NOT 直接塞进单线程命令队列」（`RobotProcessGraphEntry` 类注释）。
因此 robot 大类组的收口方向 SHALL 是**复用同一个全局 actor**，而不是新建 per-client owner：
`RobotProcessGraphEntry.initializeGraph()` 在 `globalActor.start()` 之前把
`ProcessStateChannel`（`ProcessGlobalActorRuntime` 已实现）注入 `NacosServiceWatcher` 与
`NettyRobotClient`，与 `robotClientManager.setGlobalActor(globalActor)` 同一处接线。
`RobotCommandSink.registerPeriodicTask` 提供 tick 驱动能力，SHALL NOT 新建并发结构。

#### D7.3 逐链裁定

1. **`awaitTcpReady` 链**：`void awaitTcpReady(serviceName, timeoutMs, Consumer<ServiceInstance> observer)`，
   投递 `AwaitTcpReadyCommand` 到全局 actor；owner 线程内若 `readyInstances` 已就绪直接
   `observer.accept(instance)`，否则注册具名 `AwaitTcpReadyTickTask`（按 1000ms 周期经
   `registerPeriodicTask` 按时间判断，deadline 到达仍无实例则 `observer.accept(null)`），
   **SHALL NOT 保留 `synchronized`/`wait`/`notifyAll`**。`RobotClientManager.initialize()` 的
   `awaitTcpReady` 之后动作改由具名 `LoginServerReadyCallback` 承接；超时失败由回调在 actor
   线程记录业务日志（原 `IllegalStateException` 同步抛出改为异步告警，SHALL 在 impact 标注）。
2. **地址快照链**：4 个 getter 合并为
   `queryServerEndpoints(Consumer<ServerEndpointSnapshot>)`，owner 线程内构造含
   login/gate host+port 的不可变快照（`record` 或普通 POJO，一文件一主体），回调在
   `RobotClientManager.applyServerAddresses(snapshot)` 回写 `properties`；`updateServerAddresses()`
   由 `ServerAddressUpdateTask`（已在 actor tick 上）与启动回调分别投递查询命令。
3. **`NettyRobotClient` 状态链**：13 volatile / 9 Atomic / 2 容器降级为普通字段 / `HashMap` /
   `ArrayList`，注释写明「仅由 `vt-robot-global-actor-` 独占读写」；
   `asyncExecutor` 字段 SHALL 保留（`RobotProcessGraphSmokeTest` 形态锁断言该字段存在），
   但 `startHeartbeat` 与 `runAsync` 改投具名 `*Command` 到全局 actor，
   `runHeartbeatLoop` 的 `Thread.sleep` 循环改 tick 驱动 `RobotHeartbeatTickTask`（每 5000ms
   判断一次，SHALL NOT 把 sleep 循环塞进命令队列）；Netty 回调与会话 handler 的写改具名命令。
   `RobotSessionCallback`（子批 3a 引入，现由框架状态 owner 回调）SHALL 经
   `RobotCommandSink`/`ProcessStateChannel` 回投到 robot 全局 actor 后再写 `sessionId`，
   与 D6.3 的「回调→命令回投」同构。
4. **`connectToLoginServer(...)` 的 `CompletableFuture`**：由 Netty 连接回调在 I/O 边界完成，
   装配期 `.get()` 阻塞在启动线程，SHALL NOT 改为命令等待（D3 禁 `CompletableFuture` 等待于业务文件）；
   其 `connected` / `running` 状态的写经具名命令回投 actor。

#### D7.4 回归面与验收判据

- **语义锁**：`RobotProcessGraphSmokeTest` 的 `NettyRobotClient.class.getDeclaredField("asyncExecutor")`
  与 `RobotProcessGraphEntry` / `RobotClientManager` 不得持有 `ExecutorService` 断言 SHALL 保持；
  `RobotProcessGraphSmokeTest` 的 tick 探针与命令及时性用例 SHALL 保持绿。
- **测试面**：`RobotHandlerCollectionTest` / `RobotRuntimeWiringTest` 只 mock 这两个类，
  签名变化后需同步 `verify`/`doAnswer`；`NacosServiceWatcher` 目前无独立单测，
  `RobotClientManager.initialize()` 的启动时序由 `RobotRuntimeWiringTest` 覆盖。
- **门禁**：销 2 条基线（18 → 16，其余 16 条为规则 5 明确保留的框架合法边界，
  SHALL NOT 再销项）；同步 18 个文件共 31 处计数断言与
  `ThreadOwnershipBaselineClosureContractTest` 口径；第 13 步新增 `commandSink.submit` /
  `globalActor.submit` 投递点 SHALL 声明单一方向且与 `ROUTE_COMPAT` 相容。
- **验收**：逐链 `-Dtest=Robot*Test` 定向测试 + `check_all.py` 14 步 + 全库测试通过，
  单独本地 commit（未 push）。

### 逐文件收口方案表（任务 0.2 实证）

| 文件 | 越界写来源 | 同步 API 需改回调 | 收口方案 |
|---|---|---|---|
| `ReconnectFlagAllocator` / `RobotReconnectTask` | 心跳巡检线程 compareAndSet、重连任务线程复位 | 无 | 重连标记改 `boolean`，与 `RobotClientManager` 同 owner（D2） |
| `RobotClient` / `RobotPlayer` | 统计任务线程读计数、连接线程写状态 | `isConnected` / 计数 getter | 状态改普通字段；统计读取改按 tick 驱动，写经具名命令 |
| `RobotClientManager` | 30/60/30s 定时、异步重连、管理线程 | `isRunning` / `getUptime` / `getRobot` | 三类执行器改 `RobotGlobalActorRuntime` 的 `registerPeriodicTask` 时间判断；`runReconnect` 的 `Thread.sleep` SHALL 改 tick 驱动状态机，SHALL NOT 塞进单线程命令队列 |
| `NettyRobotClient` | 连接线程写、发送/巡检/统计线程读（13 volatile） | 大量 getter | 写经具名命令；读按 tick 在 owner 线程内取快照 |
| `NacosServiceWatcher` | 订阅回调 wait/notify、启动线程 | `awaitTcpReady` | `synchronized`+`notifyAll` 改订阅回调投递命令，owner 线程内判定 |
| common 小类 5 文件 | 跨实例静态共享 / 订阅回调 / 多 battle 读 / DCL 单例 | `getSerializer` / `validateAndBindSession` 等 | 静态共享态收口到进程级 owner；DCL 单例改构造期注入或按 D3 回调 |
| common Netty/框架 4 文件 | 连接建立/关闭、注册、心跳（62 引用方） | `getChannels` / `isConnected` / `connectToServer` | 写经具名命令；同步返回按 D3 改回调，SHALL 在 impact 显式标注契约变化 |

**D5 裁定（2026-12-26，用户选择 ①）**：接受「同步 API 改回调命令」并继续把剩余 10 文件做完，
允许较大签名变更与回归面。子批 2b 已据此把 `GateTokenService.validateAndBindSession` 改为
`Consumer<Boolean>` 回调形态（`SimpleLoginHandler` 由具名 `LoginValidationCallback` 承接后续动作），
`RedisGateTokenService` 同步实现改为内联发布结果；`NacosServiceDiscovery` 的 `NamingService` 改为
装配期一次性发布、运行期只读，避免同步查询 API 改回调波及 8 个模块的 mock 契约。
其余同步返回 API 按逐文件实测决定：仅状态确实位于单 owner 通道时才按 D3 改回调，
装配期写完、运行期只读的状态按 D2 直接降级并写明时序边界。

**子批 3b 尝试已回退**：工作树干净、门禁与全库测试保持绿；完整回调链论证见 D6，
SHALL 按 D6.4 的链分类与 D6.5 的验收判据实施，SHALL NOT 用降级容器或扩基线绕过。

**设计冲突（已实证，SHALL 在实施前裁定）**：`RobotProcessGraphEntry` 类注释明确「长期 `Thread.sleep` 循环 SHALL NOT 直接塞进单线程命令队列（会停摆整条线程）」，而 `RobotClientManager.runReconnect` 正含 `Thread.sleep`；`ServerConnectionManager` 有 62 个引用方且多为同步返回。按 D3 全量改回调会波及 8 个模块、31 处语义锁计数断言，属**对外契约级重构**，超出「逐文件降级并发保护」的口径。因此子批 3/4 需先确认是否接受同步 API 改回调形态（见 D5）。

## Architecture Principles Compliance

1. A1：16 文件运行态由唯一 owner 线程独占，跨线程只经具名命令。
2. A3：不新增自定义平台线程池，`VirtualExecutors` 使用面收敛。
3. A6：去掉 Java 自造并发容器 / 原子类兜底，不照抄 C++ 无调用点逻辑。
4. A10：新增命令类一文件一主体、无 lambda / 方法引用 / 匿名类 / switch；改动文件在 2000 / 200 有效行内。
5. 执行点不变：`openspec/config.yaml`、`change-review.js` 的 `thread-ownership` 维度、四个 agent 检查表、`check_all.py` 第 3 步与新增语义锁。
