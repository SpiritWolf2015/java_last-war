# Tasks

## 0. 实施前实证复核

- [x] 0.1 复核 16 个目标文件共 4856 行 / 约 30 处并发 API、62 个 `ServerConnectionManager` 引用方、31 处 `32, "线程归属基线"` 语义锁计数断言，记录到 design.md Context。
- [x] 0.2 逐文件记录 owner 线程、越界写清单与需要改回调形态的同步 API，形成「收口方案表」后再动 src/main。

## 1. 子批 1：robot 小类组（4 文件）

- [x] 1.1 `ReconnectFlagAllocator` / `RobotReconnectTask` / `RobotClient` / `RobotPlayer` 的重连标记与机器人状态收口到 owner 命令通道；`AtomicBoolean` / `AtomicLong` 降级为普通字段。
- [x] 1.2 销掉 4 条基线，同步受影响的语义锁计数；跑 `check_thread_ownership_no_lock.py` 与 robot 定向测试，单独本地 commit（未 push）。

## 2. 子批 2：common 小类组（5 文件）

- [x] 2.1a `SerializerFactory`：DCL 改类初始化期一次性发布不可变实例，删除零调用点的切换/重置入口，销 1 条基线（27 → 26）。
- [x] 2.1b `InMemoryGateTokenService` / `NacosServiceDiscovery` / `CaffeineCacheService` / `RedisStore` 按 D3 命令化或单 owner 论证后降级（已按 D5 裁定接受同步 API 改回调形态）。
- [x] 2.2 销掉剩余 4 条基线（26 → 22），同步 31 处语义锁；`check_all.py` 全 14 步与全库测试通过，单独本地 commit（未 push）。

## 3. 子批 3：common Netty / 框架组（4 文件）

- [x] 3.1a `NacosAwareConnector` / `VirtualThreadServerFramework` / `VirtualThreadNettyServer` 收口：新增 `ProcessStateChannel` 派生的具名命令与窄 sink；`startSession` / `getActiveConnections` / `getClientConnection` / `getActiveConnectionCount` 按 D3 改回调并更新 `GateNettyServer`、两个 `OrderPostToGC*` handler 与 `NettyRobotClient` 调用方，同步 `MinorModuleOwnershipDemotionContractTest` 口径；销 3 条基线（22 → 19），验证与单独本地 commit（未 push）。
- [ ] 3.1b `ServerConnectionManager` 的连接/注册/心跳写经具名命令收口，同步返回 API 按 D3 改回调并更新调用方。
- [ ] 3.2 销掉剩余 1 条基线，同步语义锁；验证与单独本地 commit（未 push）。

## 4. 子批 4：robot 大类组（2 文件；`RobotClientManager` 已在子批 1 收敛）

- [ ] 4.1 `NettyRobotClient` 的 13 个 volatile 字段与 5 类 API、`NacosServiceWatcher` 的等待/唤醒收敛到 `RobotGlobalActorRuntime` 单 owner；`awaitTcpReady` 改 tick 驱动 + 回调后同步 `RobotClientManager.initialize()` 启动时序。
- [ ] 4.2 销掉 2 条基线，同步 31 处语义锁计数与 `ThreadOwnershipBaselineClosureContractTest` 口径；验证与单独本地 commit（未 push）。

## 5. 回归、同步主 spec 与归档

- [ ] 5.1 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0、`./mvnw -q test` 全库测试、`openspec validate converge-framework-thread-model --strict`、`git status --short` 确认未触碰 5 个 `.proto` 与只读外部源码；记录证据后本地 commit（未 push）。
- [ ] 5.2 按 `openspec-sync-specs` 同步 `thread-ownership-no-lock` delta 到主 spec，`openspec validate --specs` 通过。
- [ ] 5.3 归档说明注明「纯 Java 框架线程模型收口，无 C++ 语义变更，不同步对应服务器知识库」与「执行器/字段类型变化属 P1 与 P6 结构变更，发布走停服更新、不作 hotfix patch」；change 目录移至 `openspec/changes/archive/<date>-converge-framework-thread-model/`，本地 commit 后报告 hash（未 push）。
