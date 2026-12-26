# Design

## Context

批 N 归档后 `thread_ownership_allowlist.txt` 剩 38 条，16 条为框架合法边界。用户先选 common 9 条，实测发现其中 `ServerConnectionManager` / `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `NacosAwareConnector` 由 Netty 连接虚拟线程、Nacos 订阅回调与心跳调度线程共同读写（源文件注释明确「启动线程写、关闭线程取消，属跨线程发布，保留 volatile」），属框架层真实跨线程边界；按用户裁定本轮改做「小模块合并 6 条」：`ServerHealthChecker` / `ServerStateManager` / `SceneCfgSyncService` / `DamageService` / `GateNettyServer` / `SDKConnector`。

scene-server 命令化骨架（实测）：`ProcessGraphEntry.initializeGraph()` 从 `DaggerBattleRootComponent` 取 `SceneGlobalActorRuntime`，`globalActor.start()` 前经 `setGlobalActor(globalActor)` 注入 `EnhancedBattleSessionManager` 与 `GateServerManager`；`GlobalActorCommandSink.submit(ProcessGlobalCommand)` 是进程级窄接口，`ProcessGlobalCommand` 为 `@FunctionalInterface`（`extends ProcessPojo`），按 H2 禁 lambda，既有实现均为具名类。`SceneRuntimeBootstrap` 与 `ProcessGraphEntry` 同在 `sceneserver/bootstrap/` 包，包级 `getGlobalActor()` 可直接取用；`cfgSyncService.init()` 位于 `graphEntry.initializeGraph()` 之后，接线时序天然成立。

实测调用面：

| 位置 | 调用点 | 线程归属 / 结论 |
|---|---|---|
| `TryRegisterTask.run` | `SceneCfgSyncService.tryRegister()` | `scene-cfg-sync` 调度虚拟线程，与入站连接线程不同，真实越界读 |
| `SceneCfgSyncMessageHandler` | `SceneCfgSyncService.onServerMessage(...)` | CS→SS 入站连接线程，写 `registered` / `cfgRequested`，真实越界写 |
| `AllInOneRuntimeBootstrap` | `stateManager.registerServerBean` / `updateServerState` | 装配期单线程，早于健康检查器启动 |
| `ServerHealthChecker` | `stateManager.getAllServerStates` / `updateServerState` / `getServerState`、`lastHealthCheckTime` 读写 | 健康检查任务线程（运行期唯一 owner） |
| `GateNettyServer.getActiveConnections()` | `OrderPostToGCHandler` / `OrderPostToGCFromSSHandler` 的 `size()` / `entrySet()` | 只依赖 `Map` 接口，返回类型可窄化 |
| `DamageService.calculateDamage` | `LegacyCalculateDamageDelegationTest` | 生产零调用，`@Deprecated(forRemoval = true)` 遗留入口 |
| `SDKConnector.checkLoginAsync` / `checkLogin` | 无 | login-server 生产零调用，未接线示例实现 |

6 个文件均未登记 `thread_ownership_contract_scope_allowlist.txt`，不改任何 `implements` 声明，不触发 `CONTRACT_SCOPE_CHANGED`。

## Goals / Non-Goals

**Goals**：2 个跨线程入口经具名命令收口；6 文件零并发保护；销 6 条基线（38 → 32）；对外 API（除 `Map` 窄化）、日志键、消息 ID、5 个 `.proto` 与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动 common 9 条框架耦合项与其余 32 条基线；不改 `SceneGlobalActorRuntime` / `GlobalActorCommandSink` / `ProcessGlobalCommand` 骨架；不改 DI 构造点；不给 `SDKConnector` / `DamageService` 遗留入口新增生产调用点，也不删除它们；不把 `GateNettyServer.activeConnections` 的父类字段改掉（属 `VirtualThreadNettyServer` 框架边界）。

## Decisions

### D1 沿用既有 `ProcessGlobalCommand` 具名命令形态

`SceneCfgSyncService` 新增 `setGlobalActor(GlobalActorCommandSink)`；`TryRegisterTask.run()` 改为 `owner.submitTryRegister()` 投递 `SceneCfgSyncTryRegisterCommand`，`SceneCfgSyncMessageHandler` 的入口改为 `owner.submitServerMessage(...)` 投递 `SceneCfgSyncServerMessageCommand`，两个命令体在全局 actor 线程内分别调用 `tryRegisterInOwnerThread()` / `onServerMessageInOwnerThread(...)`（原主体逐字迁入）。`registered` / `cfgRequested` 改普通 `boolean`，`compareAndSet(false, true)` 改为等价的 `if (cfgRequested) return; cfgRequested = true;`（含异常分支的 `cfgRequested = false` 回填）。命令类不声明四层契约、不引入 lambda / 方法引用 / 匿名类 / switch（H1/H2/H3）；`submit(...)` 不命中 `check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES`，第 13 步 8 条基线保持不变。

### D2 单 owner 论证而非给编排层加命令通道

`ServerStateManager` 与 `ServerHealthChecker.lastHealthCheckTime` 的读写分为互不重叠的两段：装配期由 `AllInOneRuntimeBootstrap` 单线程完成（此时健康检查任务尚未 `start()`），运行期只有 `ServerHealthChecker` 的 `healthCheckTask` 一条虚拟线程读写。按规则 5「同一 owner 线程内的调用 SHALL 直接调用业务方法，SHALL NOT 经命令通道绕行」，SHALL NOT 为编排层新增第二套命令骨架；只在字段注释写明 owner 线程与装配期/运行期的时序边界。

### D3 返回类型窄化不动父类字段

`GateNettyServer.getActiveConnections()` 的返回类型由 `ConcurrentHashMap<Long, ChannelHandlerContext>` 改为 `Map<Long, ChannelHandlerContext>`，删本文件 `ConcurrentHashMap` import。父类 `VirtualThreadNettyServer.activeConnections` 仍是 `ConcurrentHashMap` 并登记在 common 框架基线（本轮不动），两个 handler 的 `size()` / `entrySet()` 调用在 `Map` 接口上语义等价。这是唯一一处对外签名变化，SHALL 在 Impact 与归档说明显式标注。

### D4 遗留/未接线实现按「示例实现」口径降级

`DamageService.LEGACY_DAMAGE_API_WARNED` 改实例字段 `boolean`，`compareAndSet(false, true)` 改 `if (!warned) { warned = true; ... }`，并同步销掉 `BattleLayerContractTest.ALLOWED_STATIC_STATE` 的静态状态登记；该入口零生产调用，仅 1 个测试，告警限流的原子性在单测试线程内无意义。`SDKConnector` 的 `platformConnectors` / `pendingRequests` 改 `HashMap`，`AtomicInteger requestIdGenerator` 改 `int` + `++requestIdGenerator`（初值 1000、首次 1001 等价）；`SdkLoginCheckTask` 里的 `pendingRequests.remove(requestId)` 属潜在越界写，SHALL 在 follow-up 登记「后续接线时先把任务完成回调经命令通道收口」，本批 SHALL NOT 为其新增生产入口。

### D5 Risks / Trade-offs

- **配置握手写时序**：`onServerMessage` 由连接线程就地写改为全局 actor 命令体写，`AskRegisteRet` 到 `AskAllCfgList` 之间多一次命令队列往返；`owns()` 判定与消息 ID 不变，且 `cfgSyncService.init()` 仍在 `nettyServer.start()` 之后，C++ `IfInitAll` 语义（只请求一次）由 owner 线程内的 `cfgRequested` 保证。
- **all-in-one 编排时序依赖**：容器降级依赖「装配期写完、任务线程才启动」这一实测时序；SHALL 在语义锁里锁定 `ServerHealthChecker.start()` 在 `init()` 中被装配入口显式调用，SHALL NOT 后续把状态更新改到其它线程而回添并发容器。
- **HashMap 允许 null key 的语义差异**：`SDKConnector.platformConnectors` 由 `ConcurrentHashMap` 改为 `HashMap` 后，空平台请求不再由 `ConcurrentHashMap.get(null)` 触发 NPE 兜底，改为走显式的 `connector == null` 分支返回 `Unsupported platform` 失败响应，并在分支内清理 `pendingRequests`（原先会残留 1 个待处理请求）。`SdkConnectorTest` 的断言与注释同步适配；失败响应契约与 ID 序列不变。
- **未收口项**：common 9 条框架耦合项、robot-client 7 条、其余 32 条基线（含 16 条框架合法边界）与 `SDKConnector` 接线后的命令化，SHALL 在 follow-up 如实登记。

## Architecture Principles Compliance

- **A1**：6 个文件的运行态由唯一 owner 线程独占，跨线程只经具名命令。
- **A6**：去掉 Java 自造的并发容器与原子类兜底。
- **A10**：新增类一文件一主体、无 lambda / 匿名类 / switch，不改 DI 构造点数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 13 步与本批新增语义锁。
