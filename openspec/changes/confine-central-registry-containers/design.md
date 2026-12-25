# Design

## Context

批 L 归档后 `thread_ownership_allowlist.txt` 剩 51 条，16 条为框架合法边界。本批处理 central-server 5 条「进程级注册表 / 全局单例」：`GuildManager` / `InventoryManager` / `QuestManager` / `RankingService` / `UserStatusService`。

中心服命令化骨架（实测）：`CentralProcessGraphEntry.initializeGraph()` 构造 `ActorCommandSink(globalActor)` 与 `CentralActorExecutor(actorCommandSink)`；`ActorCommandSink.accept(Runnable)` 把命令包装成 `RunnableCommand` 投递 `CentralGlobalActorRuntime`；`CentralRuntimeBootstrap` 在图初始化后取 `graphEntry.getActorCommandSink()`，逐个 `configureXxx(service, commandSink)` 注入 handler。既有 `*Command` 类形态为 `implements Runnable` + 持有 `*Service` 实现类 + `run()` 内单行/多行委托，不声明四层契约。

实测调用面（13 个连接线程就地调用点）：

| 位置 | 调用点 | 现状 |
|---|---|---|
| `RankingHandler` | `rankingService.getRankingList/getPlayerRanking/getFriendRanking` | 3 处，连接线程直调 |
| `UserMessageHandler` | `userService.getUserInfo/updateUserStatus/getOnlineFriends` | 3 处，连接线程直调 |
| `ReportGCMsgHandler` | `userStatusService.handleUserLogin/handleCompleteUserInfo/handleChangeNickName/handleChangeHeaderId` + 3 处 `resolveUserIdByNsid` + `guideLoginService.rejectGuideBattleRelogin` | 7 处，连接线程直调 |

其余 service 侧调用点（`BattleManager` / `BattleSettlementService` / `GuideBattleSettlementService` / `AskUserGoHallService` / `GuideBattleCreationService` / `GuideLoginService.postCurrentGuideSteps` / `MatchmakingService` / `UserStatusService` 内部）均由既有具名命令或周期任务在全局 actor 线程内触发；`UserStatusService.init()` 在 `CentralRuntimeBootstrap.start()` 启动期单线程调用；`setActorExecutor` 在图入口启动期调用。5 个文件均未登记 `thread_ownership_contract_scope_allowlist.txt`，不改 `implements ProcessService`，不触发 `CONTRACT_SCOPE_CHANGED`。

## Goals / Non-Goals

**Goals**：13 个连接线程就地调用点全部经具名命令收口；5 文件零并发容器；销 5 条基线（51 → 46）；对外 API、日志键、消息 ID、5 个 `.proto` 与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动 `GuildHandler`（零生产调用点的示例实现）与其余 46 条基线；不改 `CentralActorExecutor` / `ActorCommandSink` / `RunnableCommand` 骨架；不改 DI 构造点；不改 `GuideLoginContractTest` / `GuideBattleEntryContractTest` / `GuideStepCompletionContractTest` 的路由/发号断言文字。

## Decisions

### D1 沿用既有 `Runnable` 命令形态，不新增框架类

`ReportGCMsgHandler` 已持有 `Consumer<Runnable> commandSink`；`RankingHandler` / `UserMessageHandler` 各加 `configureCommandSink(Consumer<Runnable>)`，由 bootstrap 在 `commandSink` 取出后接线。新增命令类 `implements Runnable`，与 `GuideBattleCommand` / `AskUserGoHallCommand` 同形，SHALL NOT 引入 lambda / 方法引用 / 匿名类 / switch（H1/H2/H3）。命令只依赖无契约标记窄接口（`RankingOwnerSink` / `UserMessageOwnerSink`）或直接持有 service（与既有命令一致），SHALL NOT 因新增字段触发 J9 / J10。

### D2 把身份解析并入既有命令体，避免同 owner 线程绕行命令

`handleCompCSGuideStep` / `handleAskGuideBattle` 的 `resolveUserIdByNsid` 若在连接线程保留，就是容器越界读；若改成「命令内再投递命令」，违反 `check_cross_thread_dispatch.py` 第 13 步「同 owner 线程内 SHALL 直接调用业务方法」。因此把 userId 解析移入 `GuideStepCompCommand.run()` / `GuideBattleCommand.run()`（新增 `UserStatusService` 构造参数），命令体先解析再调 `completeStep` / `create`。`GuideLoginCommand` 同理承接 ASK_LOGIN 全段：`rejectGuideBattleRelogin` → `handleUserLogin` → `resolveUserIdByNsid` → `postCurrentGuideSteps`，且保留 `commandSink.accept(new GuideLoginCommand(` 形态以维持 `GuideLoginContractTest` 的 S11 断言。

### D3 三个写分支合并为一个 `UserStatusCommand`

`COMPLETE_INFO` / `CHANGE_NICK_NAME` / `CHANGE_HEADER_ID` 三分支形态一致（proto 解析 + `userStatusService.handleXxx` + 异常日志），新增 1 个 `UserStatusCommand` 携带 `otherMsgId` / `nsid` / `otherMsg` / `ctx`，在 owner 线程内按 `otherMsgId` 分派；SHALL NOT 用一个 handler 通用命令把已命令化的匹配/引导分支也拖进同线程绕行。`ReportGCMsgHandler` 的 10 个分发分支、消息 ID 常量与 `return 8195` 保持不变。

### D4 容器降级保持方法体零改动

字段声明类型仍为 `Map<...>` / `Set<...>`，只改初始化：`new ConcurrentHashMap<>()` → `new HashMap<>()`，`ConcurrentHashMap.newKeySet()` → `new HashSet<>()`。`QuestManager` 的 `putIfAbsent`、`UserStatusService` 的 `remove(key, value)` 都是 `Map` 默认方法，`HashMap` 具备等价语义；`allNickNames` 的 `add/remove/contains` 在 `HashSet` 上等价。注释补「仅由中心服全局 actor 线程读写」，不改日志模板与键。

### D5 Risks / Trade-offs

- **`GuildHandler` 未接线**：`message/handler/GuildHandler.java` 全库零生产调用点（`MessageHandlerInterface` 无其它实现与注册处），其 `guildManager.promoteMember/demoteMember/kickMember` 同步方法不构成实际连接线程写入。SHALL 在 follow-up 登记「后续接线时先命令化」，本批 SHALL NOT 为示例实现新增入口或装配。
- **`supplyAsync` 返回契约不变**：`GuildManager` / `InventoryManager` / `QuestManager` 仍返回 `CompletableFuture`，`computeXxx` 仍在 `CentralActorExecutor` 桥接的全局 actor 线程执行，`.thenAccept` 回调链零改动。
- **示例实现的下行**：`RankingHandler` / `UserMessageHandler` 的 `sendXxxResponse` 当前只记日志、不写 `ctx`，命令化不改变下行时序；真实协议补齐另开批次。
- **未收口项**：`AchievementManager` / `LeaderboardManager` / `TeamManager` 的 `ReadWriteLock`、`SceneServerRegistry` 的 `synchronized`、匹配态容器、以及其余 46 条基线（含 16 条框架合法边界），SHALL 在 follow-up 如实登记。

## Architecture Principles Compliance

- **A1**：5 个注册表运行态由中心服全局 actor 线程独占，跨线程只经具名命令。
- **A6**：去掉 Java 自造的并发容器兜底。
- **A10**：新增类一文件一主体、无 lambda / 匿名类 / switch，不改 DI 构造点数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 13 步与本批新增语义锁。
