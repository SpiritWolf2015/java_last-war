# Design

## Context

批 M 归档后 `thread_ownership_allowlist.txt` 剩 46 条，16 条为框架合法边界。本批处理 central-server 剩余 8 条：`AchievementManager` / `SceneServerRegistry` / `LeaderboardManager` / `MatchRoomNomal` / `MatchTeam` / `BattleMatchmaker` / `Team` / `TeamManager`。

中心服命令化骨架（实测，与批 M 一致）：`CentralProcessGraphEntry.initializeGraph()` 构造 `ActorCommandSink(globalActor)` 与 `CentralActorExecutor(actorCommandSink)`；`ActorCommandSink.accept(Runnable)` 把命令包装成 `RunnableCommand` 投递 `CentralGlobalActorRuntime`；`CentralRuntimeBootstrap` 在图初始化后取 `graphEntry.getActorCommandSink()`，逐个 `configureXxx(service, commandSink)` 注入 handler。既有 `*Command` 类形态为 `implements Runnable` + 持有 service 实现类 + `run()` 内委托，不声明四层契约。

实测调用面：

| 位置 | 调用点 | 线程归属 |
|---|---|---|
| `SsAskRegisteHandler.handle` | `sceneServerRegistry.register(ssid, channel)` | SS 连接虚拟线程，真实越界写 |
| `SsToCsHeartbeatHandler.handle` | `sceneServerRegistry.touchPing(ssid)` | SS 连接虚拟线程，真实越界写 |
| `BattleManager` / `MatchmakingService` / `GuideBattleCreationService` | `addBattleNum` / `selectLeastLoadedSsid` / `findChannel` / `hasInstances` / `unregister` / `getBattleNum` | 既有具名命令或全局 actor 周期任务内 |
| `BattleAchievementFacade` | `AchievementManager` 的 10 个方法 | `BattleSettlementService.onBattleSettled`（`FinishBattleCommand` 内）与启动期 `init()` |
| `MatchListNomal` / `MatchMgr` | `new MatchRoomNomal` / `new MatchTeam` / `stoppedPlayers` 读写 | `MatchMgr.update()`（全局 actor 100ms tick）与匹配命令内 |
| `LeaderboardManager` / `TeamManager` / `Team` / `BattleMatchmaker` | 全部 | 只有 `src/test` 引用，无生产构造点 |

`SceneServerIdentity.writeSsid(ctx.channel(), ssid)` 写的是 Netty channel 属性、`NetUtils.sendMsg` 是回包，二者属会话级动作，不构成注册表运行态越界，SHALL 留在连接线程。

8 个文件均未登记 `thread_ownership_contract_scope_allowlist.txt`，不改任何 `implements ProcessService` / `ProcessDao` 声明，不触发 `CONTRACT_SCOPE_CHANGED`。

## Goals / Non-Goals

**Goals**：2 个连接线程就地写入点全部经具名命令收口；8 文件零并发保护；销 8 条基线（46 → 38）；对外 API、日志键、消息 ID、5 个 `.proto` 与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动 4 个未接线示例实现的生产接线（不为它们新增入口）；不改 `CentralActorExecutor` / `ActorCommandSink` / `RunnableCommand` 骨架；不改 DI 构造点；不改既有引导语义锁的路由/发号断言文字；不删除示例实现类。

## Decisions

### D1 沿用既有 `Runnable` 命令形态，不新增框架类

`SsAskRegisteHandler` / `SsToCsHeartbeatHandler` 各加 `configureCommandSink(Consumer<Runnable>)`，由 bootstrap 在 `commandSink` 取出后接线。新增 `SceneServerRegisterCommand` / `SceneServerPingCommand` 两个 `implements Runnable` 命令，与 `FinishBattleCommand` / `AskUserGoHallCommand` 同形：字段直接持有 `SceneServerRegistry` 与解析后的标量，`run()` 单行委托到 `register` / `touchPing`。SHALL NOT 引入 lambda / 方法引用 / 匿名类 / switch（H1/H2/H3）；命令类不声明四层契约，SHALL NOT 因新增字段触发 J9 / J10；`commandSink.accept(...)` 不命中 `check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES`，第 13 步 8 条基线保持不变。

### D2 只在连接线程保留解析与会话级动作

`SsAskRegisteHandler.handle` 仍做 proto 解析、`SceneServerIdentity.writeSsid`、日志与 `CSToCS.AskRegisteRet` 回包；只把 `sceneServerRegistry.register` 换成命令投递。`SsToCsHeartbeatHandler.handle` 仍做 `HeartbeatTime.extract`、`SceneServerIdentity.readSsid`、组包与 `PingRet` 回包；只把 `touchPing` 换成命令投递。命令体不含 `ChannelHandlerContext` 与 proto 对象，跨线程只传不可变标量 / channel 引用（channel 是连接句柄、不是注册表运行态）。

### D3 去锁保持方法体业务逻辑逐字等价

`AchievementManager` / `LeaderboardManager` / `TeamManager` 的 `lock.readLock().lock()` + `try { ... } finally { lock.writeLock().unlock(); }` 去掉包裹后，保留括号内业务代码原样（含嵌套的 `getPlayerAchievement` 调用、监听器通知与返回分支）；`SceneServerRegistry` 的 `synchronized (lock)` 块同样只去掉块与 `lock` 字段。`HashMap` 具备 `Map.putIfAbsent` / `remove(key, value)` 等价默认方法，`HashSet` / `TreeSet` / `ArrayList` 的 `add/remove/contains/迭代` 语义等价；`getMembers()` 仍返回 `new ArrayList<>(members)` 防御性拷贝。

### D4 静态 ID 序列按 C++ 原件降级为普通计数

`MatchRoomNomal.ROOM_ID_SEQ` 与 `MatchTeam.TEAM_ID_SEQ` 的注释已写明对应 C++ 的 `static UINT32 sTeamId` 之类主线程计数器，且实测构造点全在全局 actor 线程。改为 `private static int roomIdSeq = 0;` / `private static int teamIdSeq = 0;` 并在构造里 `++roomIdSeq` / `++teamIdSeq`，首次取值仍为 1，`AtomicInteger.incrementAndGet()` 的可见性保证在单 owner 下无意义。`TeamManager` 的两个 `AtomicLong`（初值 1000 / 1）改为 `long` 字段 + `++field`，取值序列等价。以上均为「唯一 ID 序列」类基线，符合规则 3 第 3 类「收口后降级为普通 long」的既定路径。

### D5 Risks / Trade-offs

- **未接线示例实现**：4 个类全库只有测试引用，降级不改变任何生产行为；SHALL NOT 借本批给它们新增入口或装配。
- **命令投递后写时序**：`register` / `touchPing` 由连接线程就地写改为 owner 线程异步写，回包不再等待登记完成。C++ 侧 `CCSKernel` 的注册与心跳同在主线程串行，Java 全局 actor 同样是串行命令队列，语义上仍是「先投递、后消费」；`selectLeastLoadedSsid` 等读点在 owner 线程，读到的一定是已消费过的前序命令结果，SHALL NOT 出现半状态。
- **`synchronizedSortedSet` 去包装**：`LeaderboardManager.updateRankings()` 遍历 `SortedSet` 并 `entry.setRank(rank++)`，原本在写锁内执行；去包装后仍只在 `updatePlayerScore` / `updateBattleResult`（owner 线程）调用，读侧 `getTopEntries` 返回拷贝，无并发迭代。
- **未收口项**：其余 38 条基线（含 16 条框架合法边界）、`GuildHandler` 未接线示例实现，SHALL 在 follow-up 如实登记。

## Architecture Principles Compliance

- **A1**：8 个文件的运行态由中心服全局 actor 线程独占，跨线程只经具名命令。
- **A6**：去掉 Java 自造的锁、并发容器与原子类兜底。
- **A10**：新增类一文件一主体、无 lambda / 匿名类 / switch，不改 DI 构造点数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 13 步与本批新增语义锁。
