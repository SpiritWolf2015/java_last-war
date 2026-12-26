# Proposal

## Why

批 M（`2026-12-25-confine-central-registry-containers`）归档后 `thread_ownership_allowlist.txt` 剩 46 条，其中 16 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，按 `线程归属与零额外加锁规则.md` §3 规则 3 SHALL NOT 销项。central-server 剩余 8 条是本次收口范围，其 Workflow follow-up 已如实登记：

| 文件 | 登记的违规 API | reason |
|---|---|---|
| `achievement/AchievementManager.java` | `.lock(),.unlock(),ConcurrentHashMap,CopyOnWriteArrayList,ReadWriteLock` | 进程级注册表 / 全局单例 |
| `connection/SceneServerRegistry.java` | `synchronized` | 进程级注册表 / 全局单例 |
| `leaderboard/LeaderboardManager.java` | `.lock(),.unlock(),Collections.synchronizedSortedSet(,ConcurrentHashMap,CopyOnWriteArrayList,ReadWriteLock` | 进程级注册表 / 全局单例 |
| `match/list/MatchRoomNomal.java` | `AtomicInteger` | 存量业务态并发保护 |
| `match/team/MatchTeam.java` | `AtomicInteger,ConcurrentHashMap` | 存量业务态并发保护 |
| `matchmaking/BattleMatchmaker.java` | `CopyOnWriteArrayList` | 存量业务态并发保护 |
| `team/Team.java` | `CopyOnWriteArrayList` | 存量业务态并发保护 |
| `team/TeamManager.java` | `.lock(),.unlock(),AtomicLong,ConcurrentHashMap,CopyOnWriteArrayList,ReadWriteLock` | 进程级注册表 / 全局单例 |

实测 8 个类型的调用面，结论分三类：

1. **唯一真实越界写入**：`SceneServerRegistry` 的 16 个生产调用点里，`SsAskRegisteHandler.handle` 的 `register(ssid, channel)` 与 `SsToCsHeartbeatHandler.handle` 的 `touchPing(ssid)` 落在 SS 连接虚拟线程；其余 14 处（`BattleManager` / `MatchmakingService` / `GuideBattleCreationService`）都在既有具名命令或全局 actor 周期任务内。按规则 4 SHALL 先经命令通道收口，SHALL NOT 靠保留 `synchronized` 压住症状。
2. **已在 owner 线程的生产路径**：`AchievementManager` 由 `BattleAchievementFacade`（`BattleSettlementService.onBattleSettled`，`FinishBattleCommand` 命令体内）与启动期 `init()` 使用；`MatchRoomNomal` 只由 `MatchListNomal` 在 `MatchMgr.update()`（全局 actor 100ms tick）构造，`MatchTeam` 只由 `MatchMgr.userCreateTeam`（匹配命令内）构造，其 `stoppedPlayers` 的读写也全部经 `MatchMgr` 的周期 tick / 命令体。
3. **未接线示例实现**：`LeaderboardManager` / `TeamManager` / `Team` / `BattleMatchmaker` 全库只有 `src/test` 引用（`CentralManagerTest` / `CentralRemainingTest` 等），无生产构造点；`Team` 仅被 `TeamManager` 使用。锁与并发容器没有任何跨线程必要。

中心服已有成熟的命令化骨架（`Consumer<Runnable> commandSink` + `implements Runnable` 具名命令 + `CentralRuntimeBootstrap` 在图初始化后显式接线），本批沿用该形态，不新增框架类、不改 DI 构造点。

## What Changes

- **调用面命令化（2 个就地写入点）**：新增 `SceneServerRegisterCommand` / `SceneServerPingCommand` 两个具名 `Runnable` 命令；`SsAskRegisteHandler` 与 `SsToCsHeartbeatHandler` 各加 `configureCommandSink(Consumer<Runnable>)`，把 `sceneServerRegistry.register` / `touchPing` 改为 `commandSink.accept(new XxxCommand(...))`；`CentralRuntimeBootstrap` 在图初始化后接线。连接上的 `SceneServerIdentity.writeSsid` 与 `NetUtils.sendMsg` 回包属会话级动作，SHALL 留在连接线程，SHALL NOT 拖进命令体。
- **8 个文件并发保护降级**：`ReadWriteLock` / `.lock()` / `.unlock()` / `synchronized` 块全部去除；`ConcurrentHashMap` → `HashMap`、`CopyOnWriteArrayList` → `ArrayList`、`Collections.synchronizedSortedSet(new TreeSet<>())` → `new TreeSet<>()`；`AtomicLong` 两个 ID 序列 → 普通 `long` 字段（`++field` 保持首次取值等价）；`static final AtomicInteger` 两个静态 ID 序列 → `static int` + `++field`（对齐 C++ 原件的 `static UINT32` 计数器）；字段声明类型仍为 `Map` / `List` / `SortedSet` / `Set`，方法体业务逻辑、日志键与对外 API 零改动。
- **基线销 8 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除这 8 个文件的登记条目，46 → 38；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有 14 个源码语义锁中「线程归属基线 46 条」共 24 处断言为 38；新增 `CentralRemainingOwnershipContractTest`，把「回添并发保护 / 回添基线条目」「恢复连接线程就地写入」「改空门禁判据 / 抬高基线」三类回退变成真红。
- **本 change 不做**：不动其余 38 条基线与 16 条框架合法边界；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改消息 ID、协议线格式、5 个 `.proto` 与 C++ 对齐结论；不给 4 个未接线示例实现新增生产入口；不删除未接线示例实现（销项以容器降级为准，删除另开批次）。

## Capabilities

### New Capabilities

- `central-remaining-ownership-demotion`：定义 8 个中心服文件 SHALL 由中心服全局 actor 线程独占、SHALL 零并发保护，连接线程 SHALL 只经具名命令投递、线程归属基线 SHALL 只减不增销 8 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：2 个 handler + 2 个新增命令类 + `CentralRuntimeBootstrap` 接线、8 个降级文件、`scripts/ci/thread_ownership_allowlist.txt`（销 8 条）、既有 14 个语义锁的计数断言适配、新增 `CentralRemainingOwnershipContractTest`。
- 门禁：第 3 步线程归属 `allowlist=38 used=38 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型、静态字段形态与构造器方法体变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（线程归属与职责边界）、**A6**（不引入 Java 自造并发兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
