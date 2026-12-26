# Tasks

## 0. 实施前实证复核

- [x] 0.1 复核 16 个目标文件共 4856 行 / 约 30 处并发 API、62 个 `ServerConnectionManager` 引用方、31 处 `32, "线程归属基线"` 语义锁计数断言，记录到 design.md Context。
- [x] 0.2 逐文件记录 owner 线程、越界写清单与需要改回调形态的同步 API，形成「收口方案表」后再动 src/main。
- [x] 0.3 论证 `ServerConnectionManager` 回调链（design.md D6）：精确调用面实证、否决「模块全局 actor 作 owner」、裁定「独立 owner + 命令→回调→命令回投」、逐链分类与回归面/验收判据。

- [x] 0.4 论证 robot 大类组回调链（design.md D7）：以 `RobotGlobalActorRuntime` 为唯一 owner，`awaitTcpReady` 改 tick 驱动 + 回调、4 个 getter 合并地址快照、`NettyRobotClient` 状态降级与 asyncExecutor 任务回投。

## 1. 子批 1：robot 小类组（4 文件）

- [x] 1.1 `ReconnectFlagAllocator` / `RobotReconnectTask` / `RobotClient` / `RobotPlayer` 的重连标记与机器人状态收口到 owner 命令通道；`AtomicBoolean` / `AtomicLong` 降级为普通字段。
- [x] 1.2 销掉 4 条基线，同步受影响的语义锁计数；跑 `check_thread_ownership_no_lock.py` 与 robot 定向测试，单独本地 commit（未 push）。

## 2. 子批 2：common 小类组（5 文件）

- [x] 2.1a `SerializerFactory`：DCL 改类初始化期一次性发布不可变实例，删除零调用点的切换/重置入口，销 1 条基线（27 → 26）。
- [x] 2.1b `InMemoryGateTokenService` / `NacosServiceDiscovery` / `CaffeineCacheService` / `RedisStore` 按 D3 命令化或单 owner 论证后降级（已按 D5 裁定接受同步 API 改回调形态）。
- [x] 2.2 销掉剩余 4 条基线（26 → 22），同步 31 处语义锁；`check_all.py` 全 14 步与全库测试通过，单独本地 commit（未 push）。

## 3. 子批 3：common Netty / 框架组（4 文件）

- [x] 3.1a `NacosAwareConnector` / `VirtualThreadServerFramework` / `VirtualThreadNettyServer` 收口：新增 `ProcessStateChannel` 派生的具名命令与窄 sink；`startSession` / `getActiveConnections` / `getClientConnection` / `getActiveConnectionCount` 按 D3 改回调并更新 `GateNettyServer`、两个 `OrderPostToGC*` handler 与 `NettyRobotClient` 调用方，同步 `MinorModuleOwnershipDemotionContractTest` 口径；销 3 条基线（22 → 19），验证与单独本地 commit（未 push）。
按 design.md D6 逐链实施，每条链独立验证后再合并：

- [x] 3.1b-1 建独立 `vt-<role>-conn-state-` owner 通道与窄 sink，状态降为普通 `HashMap` / `boolean` / `long`；Netty 连接回调、心跳调度、Nacos 订阅回调的写经具名命令收口；装配期写入的 `serverMessageHandlers` 按 D2 保持 `HashMap` 与同步 `getServerMessageHandlerCount`（D6.1）。
- [x] 3.1b-2 A 类纯日志链（6 处 `trySendMsg`）：统一 `SendResultLogCallback`，`BattleSyncAllBattleInfoService.reportToCentral()` 改 `void`，2 个测试改 `doAnswer`（D6.4 第 1 条）。
- [x] 3.1b-3 B 类决策链（central 2 处 `trySendMsg`）：`DispatchCommandSink` 经 `CentralRuntimeBootstrap` 显式注入 `MatchmakingService` / `GuideBattleCreationService`；`legacyOk` 后续整段分支拆成具名 `XxxCreateBattleResultCommand` 回投 central 全局 actor，失败分支 `rollbackPlayersToLobby` / `battleInfo.clear(1)` / `sendAskRet` 回原 owner 执行（D6.4 第 2 条）。
- [x] 3.1b-4 C 类查询链（3 处）：`MatchmakingService.createBattle` 的 `hasServerConfig` 后半段拆 `CreateBattleReadyCommand` 回投；`selectedSceneSsId` 的 `getConnection` 改 `queryConnection` 回调且只回投不可变 `Integer`；`SceneCfgSyncService` 的 `hasServerConfig` 改 `queryServerConfig` 回调并经 `GlobalActorCommandSink` 回投 `SceneCfgSyncRegisterCommand`（D6.4 第 3 条）。
- [x] 3.1b-5 方向声明统一按 D6.3 表：process→process 回投用 `PROCESS_TO_IO` 别名归一，SHALL NOT 新增 `ThreadDispatchRoute` 枚举值、SHALL NOT 破坏 `ThreadDispatchRouteContractTest` 的 5 值锁；逐文件核对第 13 步 `ROUTE_UNDECLARED` / `ROUTE_DUPLICATE`。
- [x] 3.2 销掉剩余 1 条基线（19 → 18），同步 18 个文件共 31 处语义锁计数与 `ThreadOwnershipBaselineClosureContractTest` 口径；逐链定向测试 + `check_all.py` 14 步 + 全库测试通过，单独本地 commit（未 push）。

## 4. 子批 4：robot 大类组（2 文件；`RobotClientManager` 已在子批 1 收敛）

- [x] 4.1a `NacosServiceWatcher` 收口：注入 `ProcessStateChannel`，`readyInstances`/`serviceLocks`/`started` 降级，`awaitTcpReady` 改 tick 驱动 + 回调，4 个 getter 合并 `queryServerEndpoints` 快照；同步 `RobotClientManager.initialize()` 与 `ServerAddressUpdateTask`（D7.3 第 1、2 条）。
- [x] 4.1b `NettyRobotClient` 收口：13 volatile / 9 Atomic / 2 容器降级；`startHeartbeat` / `runAsync` / Netty 回调 / 会话 handler 的写改具名命令投 robot 全局 actor，`runHeartbeatLoop` 改 tick 驱动；保留 `asyncExecutor` 字段形态锁（D7.3 第 3、4 条）。
- [x] 4.2 销掉剩余 1 条基线（17 → 16），同步 31 处语义锁计数与 `ThreadOwnershipBaselineClosureContractTest` 口径；验证与单独本地 commit（未 push）。

## 5. 回归、同步主 spec 与归档

- [ ] 5.1 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0、`./mvnw -q test` 全库测试、`openspec validate converge-framework-thread-model --strict`、`git status --short` 确认未触碰 5 个 `.proto` 与只读外部源码；记录证据后本地 commit（未 push）。
- [ ] 5.2 按 `openspec-sync-specs` 同步 `thread-ownership-no-lock` delta 到主 spec，`openspec validate --specs` 通过。
- [ ] 5.3 归档说明注明「纯 Java 框架线程模型收口，无 C++ 语义变更，不同步对应服务器知识库」与「执行器/字段类型变化属 P1 与 P6 结构变更，发布走停服更新、不作 hotfix patch」；change 目录移至 `openspec/changes/archive/<date>-converge-framework-thread-model/`，本地 commit 后报告 hash（未 push）。
