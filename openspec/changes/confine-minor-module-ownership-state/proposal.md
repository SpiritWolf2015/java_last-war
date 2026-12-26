# Proposal

## Why

批 N（`2026-12-26-confine-central-remaining-ownership-state`）归档后 `thread_ownership_allowlist.txt` 剩 38 条，其中 16 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，按 `线程归属与零额外加锁规则.md` §3 规则 3 SHALL NOT 销项。实测 common 9 条多为 Netty 连接虚拟线程 / Nacos 订阅回调 / 心跳调度线程构成的框架层真实跨线程边界，本轮按用户裁定改做「小模块合并 6 条」：

| 文件 | 登记的违规 API | reason |
|---|---|---|
| `all-in-one/.../orchestration/ServerHealthChecker.java` | `ConcurrentHashMap` | 存量业务态并发保护 |
| `all-in-one/.../orchestration/ServerStateManager.java` | `ConcurrentHashMap` | 进程级注册表 / 全局单例 |
| `scene-server/.../connection/SceneCfgSyncService.java` | `AtomicBoolean` | 进程级配置表 |
| `scene-server/.../process/DamageService.java` | `AtomicBoolean` | 存量业务态并发保护 |
| `gate-server/.../gateserver/GateNettyServer.java` | `ConcurrentHashMap` | 存量业务态并发保护 |
| `login-server/.../loginserver/sdk/SDKConnector.java` | `AtomicInteger,ConcurrentHashMap` | 存量业务态并发保护 |

实测调用面：

1. **唯一真实越界写入**：`SceneCfgSyncService` 的 `registered` 由 `TryRegisterTask`（`scene-cfg-sync` 调度虚拟线程，每 3s）读，`onServerMessage`（CS→SS 入站连接线程，收到 `AskRegisteRet`）写 `registered` 与 `cfgRequested`。按规则 4 SHALL 先经命令通道收口，SHALL NOT 靠保留原子类压住症状。scene-server 已有 `SceneGlobalActorRuntime` + `GlobalActorCommandSink` + `ProcessGlobalCommand` 具名命令骨架，本轮沿用。
2. **可论证单 owner**：`ServerStateManager` 由 `AllInOneRuntimeBootstrap` 装配期单线程 `registerServerBean` / `updateServerState`，运行期只由 `ServerHealthChecker` 的健康检查任务线程读写；`ServerHealthChecker.lastHealthCheckTime` 由 `start()` 装配期初始化、之后只由同一健康检查任务线程读写。装配期与运行期不重叠，容器 SHALL 由唯一 owner 线程独占。
3. **返回类型窄化**：`GateNettyServer` 的 `ConcurrentHashMap` 只出现在 `getActiveConnections()` 的返回类型；字段 `activeConnections` 定义在父类 `VirtualThreadNettyServer`（common 框架边界，本轮不动），两个生产调用点只用 `size()` / `entrySet()`，返回类型改 `Map` 语义等价。
4. **零生产调用的遗留/示例实现**：`DamageService.calculateDamage` 是 `@Deprecated(forRemoval = true)` 遗留入口，全库只有 1 个测试调用，其 `static AtomicBoolean` 只是「告警一次」限流；`SDKConnector.checkLoginAsync` / `checkLogin` 在 login-server 生产代码零调用（只有 boot 的 `configure` / `init` / `destroy`），其容器与 ID 序列不构成实际跨线程写入。二者 SHALL 按「未接线示例实现」如实在 design 登记，后续接线时先命令化。

## What Changes

- **调用面命令化（2 个就地入口）**：新增 `SceneCfgSyncTryRegisterCommand` / `SceneCfgSyncServerMessageCommand` 两个具名 `ProcessGlobalCommand`；`TryRegisterTask.run()` 与 `SceneCfgSyncMessageHandler` 的入口改为 `globalActor.submit(new XxxCommand(...))`，命令体在全局 actor 线程内承接 `tryRegister` / `onServerMessage` 原主体；`SceneRuntimeBootstrap` 在图初始化后经 `setGlobalActor(graphEntry.getGlobalActor())` 接线。SHALL NOT 改动 `TryRegisterTask` 的 3s 调度周期、`SceneCfgSyncConsts` 消息 ID 与 `owns()` 归属判定。
- **6 个文件降级**：`ConcurrentHashMap` → `HashMap`、`AtomicBoolean` → `boolean`、`AtomicInteger` → `int` + `++field`（`requestIdGenerator` 初值 1000、首次 `++` 得 1001，与 `incrementAndGet()` 等价）；`getActiveConnections()` 返回类型 `ConcurrentHashMap` → `Map`；字段声明类型仍为 `Map`，方法体业务逻辑、日志键与对外 API 零改动（除返回类型窄化）。
- **基线销 6 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除这 6 个文件的登记条目，38 → 32；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有 15 个源码语义锁中「线程归属基线 38 条」共 26 处断言为 32；新增 `MinorModuleOwnershipDemotionContractTest`，把「回添并发保护 / 回添基线条目」「恢复连接线程就地写」「改空门禁判据 / 抬高基线」三类回退变成真红。
- **本 change 不做**：不动其余 32 条基线与 16 条框架合法边界、不动 common 9 条框架耦合项；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改消息 ID、协议线格式、5 个 `.proto` 与 C++ 对齐结论；不给 `SDKConnector` / `DamageService` 遗留入口新增生产调用点，也不删除它们。

## Capabilities

### New Capabilities

- `minor-module-ownership-demotion`：定义 6 个小模块文件 SHALL 由唯一 owner 线程独占、SHALL 零并发保护，配置握手的两个跨线程入口 SHALL 只经具名命令投递、线程归属基线 SHALL 只减不增销 6 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`SceneCfgSyncService` + 2 个新增命令类 + `TryRegisterTask` / `SceneCfgSyncMessageHandler` / `SceneRuntimeBootstrap` 接线、5 个降级文件、`scripts/ci/thread_ownership_allowlist.txt`（销 6 条）、既有 15 个语义锁的计数断言适配、新增 `MinorModuleOwnershipDemotionContractTest`。
- 门禁：第 3 步线程归属 `allowlist=32 used=32 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；`getActiveConnections()` 返回类型由 `ConcurrentHashMap` 窄化为 `Map`（源码兼容 `size()` / `entrySet()` 调用方），字段类型与静态字段形态变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（线程归属与职责边界）、**A6**（不引入 Java 自造并发兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
