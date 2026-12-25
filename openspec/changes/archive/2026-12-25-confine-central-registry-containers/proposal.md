# Proposal

## Why

批 L（`2026-12-25-demote-auth-service-containers`）后 `thread_ownership_allowlist.txt` 剩 51 条，其中 16 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，按 `线程归属与零额外加锁规则.md` §3 规则 3 SHALL NOT 销项。本批处理 central-server 的 5 条「进程级注册表 / 全局单例」条目：`GuildManager` / `InventoryManager` / `QuestManager` / `RankingService` / `UserStatusService`，均为 `ConcurrentHashMap`（`UserStatusService` 另有 `ConcurrentHashMap.newKeySet()`）。

实测 5 个类型的容器读写并非全部在单一 owner 线程：

- `GuildManager` / `InventoryManager` / `QuestManager` 已由 `CentralActorExecutor`（图入口 `ActorCommandSink` → `RunnableCommand` → `CentralGlobalActorRuntime`）把 `supplyAsync` 任务桥接到全局 actor，`computeXxx` 读写容器发生在 owner 线程；`BattleSettlementService` / `UserStatusService` 等 service 侧调用点也都在既有具名命令或周期任务内。
- `RankingService` 的 3 个调用点全在 `RankingHandler` 的连接线程；`UserStatusService` 的 7 个调用点在 `ReportGCMsgHandler`（4 个写分支 + 3 个身份解析读点）、3 个在 `UserMessageHandler`，以及 `GuideLoginService.rejectGuideBattleRelogin` 被 `ReportGCMsgHandler.handleAskLogin` 就地调用。这些是真实越界读写，SHALL 先经命令通道收口（规则 4），SHALL NOT 靠保留并发容器压住症状。
- `GuildHandler`（`message/handler/` 体系、`MessageHandlerInterface`）全库零生产调用点，是未接线的示例实现；其调用的 3 个同步成员方法不构成实际连接线程写入，SHALL 在 design 如实登记，后续接线时先命令化。

中心服已有成熟的命令化骨架（`Consumer<Runnable> commandSink` + `implements Runnable` 具名命令 + `CentralRuntimeBootstrap` 显式接线），本批沿用该形态，不新增框架类、不改 DI 构造点。

## What Changes

- **调用面命令化（13 个就地调用点）**：
  - `RankingHandler` / `UserMessageHandler` 各新增 1 个无契约标记窄接口与 1 个具名 `Runnable` 命令；`handle()` 改为解析 + 投递命令，原 3 个 `handleXxx` 主体（含组包与日志键）移入 `handleInOwnerThread`；`CentralRuntimeBootstrap` 在图初始化后经 `configureCommandSink(commandSink)` 接线。
  - `ReportGCMsgHandler` 的 `COMPLETE_INFO` / `CHANGE_NICK_NAME` / `CHANGE_HEADER_ID` 三个写分支改为投递新增 `UserStatusCommand`（命令体在 owner 线程内承接 `userStatusService.handleXxx`）；`ASK_LOGIN` 分支的 `rejectGuideBattleRelogin` / `handleUserLogin` / `resolveUserIdByNsid` / `postCurrentGuideSteps` 整段并入既有 `GuideLoginCommand`；`COMP_CS_GUIDE_STEP` / `ASK_GUIDE_BATTLE` 的 `resolveUserIdByNsid` 读点分别并入既有 `GuideStepCompCommand` / `GuideBattleCommand` 的命令体。保留 `commandSink.accept(new XxxCommand(` 形态与既有接线，不破坏 3 个语义锁的路由/发号断言。
- **5 个容器降级**：`GuildManager.guildCache`、`InventoryManager.itemCache/inventoryCache`、`QuestManager.questCache/playerQuestCache`、`RankingService.playerRanks`、`UserStatusService` 的 6 个容器改普通 `HashMap` / `HashSet`（字段声明类型仍为 `Map` / `Set`），`ConcurrentHashMap.newKeySet()` → `new HashSet<>()`；`putIfAbsent` / `remove(key, value)` 等 `Map` 默认方法语义等价，方法体与日志键零改动。
- **基线销 5 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除这 5 个文件的登记条目，51 → 46；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有 14 个源码语义锁中「线程归属基线 51 条」断言为 46；新增 `CentralRegistryContainerDemotionContractTest`，把「回添并发容器 / 回添基线条目」「恢复就地跨线程调用」「改空门禁判据 / 抬高基线」三类回退变成真红。
- **本 change 不做**：不动其余 46 条基线与 16 条框架合法边界；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改消息 ID、协议线格式、5 个 `.proto` 与 C++ 对齐结论；不给未接线的 `GuildHandler` 新增入口。

## Capabilities

### New Capabilities

- `central-registry-container-demotion`：定义 5 个中心服注册表的容器 SHALL 由中心服全局 actor 线程独占、SHALL 零并发容器，连接线程 SHALL 只经具名命令投递、线程归属基线 SHALL 只减不增销 5 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：3 个 handler + 5 个新增窄接口/命令类 + 3 个既有命令类 + `CentralRuntimeBootstrap` 接线、5 个注册表文件、`scripts/ci/thread_ownership_allowlist.txt`（销 5 条）、既有 14 个语义锁的计数断言适配、新增 `CentralRegistryContainerDemotionContractTest`。
- 门禁：第 3 步线程归属 `allowlist=46 used=46 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型、构造器与方法体变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（线程归属与职责边界）、**A6**（不引入 Java 自造并发兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
