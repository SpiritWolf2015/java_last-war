# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证基线 51 条 = 16 条框架合法边界 + 35 条可销项；5 个目标条目均为 `|process|ConcurrentHashMap|`，未登记契约作用域基线。
- [x] 0.2 实证 13 个连接线程就地调用点：`RankingHandler` 3、`UserMessageHandler` 3、`ReportGCMsgHandler` 7（含 `rejectGuideBattleRelogin`）；其余 service 侧调用点均在既有命令/周期任务或启动期。
- [x] 0.3 实证中心服命令化骨架：`ActorCommandSink` / `RunnableCommand` / `CentralActorExecutor` / `CentralGlobalActorRuntime`、`CentralRuntimeBootstrap` 的 `configureXxx(..., commandSink)` 接线，以及 `GuideLoginContractTest` / `GuideBattleEntryContractTest` / `GuideStepCompletionContractTest` 的源码断言形态。
- [x] 0.4 实证 `GuildHandler` 全库零生产调用点；既有语义锁断言「线程归属基线 51 条」共 24 处；当前门禁值 DI 283 点、投递 8 条、J10 `refs=155`。

## 1. 子阶段 1：3 个 handler 调用面命令化（S2）

- [x] 1.1 新增 `RankingOwnerSink` / `RankingCommand` / `UserMessageOwnerSink` / `UserMessageCommand` / `UserStatusCommand`；`RankingHandler` / `UserMessageHandler` 的 `handle()` 改解析 + 投递命令、原主体移入 `handleInOwnerThread`；`CentralRuntimeBootstrap` 经 `configureCommandSink` 接线。
- [x] 1.2 `ReportGCMsgHandler` 的 4 个 userStatus 分支改为投递命令（`ASK_LOGIN` 并入 `GuideLoginCommand`、其余 3 个并入 `UserStatusCommand`）；`handleCompCSGuideStep` / `handleAskGuideBattle` 的 `resolveUserIdByNsid` 读点移入 `GuideStepCompCommand` / `GuideBattleCommand` 命令体；保留 `commandSink.accept(new XxxCommand(` 形态与既有接线。
- [x] 1.3 跑 central-server 定向测试（含 3 个既有引导语义锁）与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：5 个容器降级与销 5 条基线（S1）

- [ ] 2.1 5 个注册表文件的 `ConcurrentHashMap` → `HashMap`、`ConcurrentHashMap.newKeySet()` → `new HashSet<>()`，删对应 import，字段注释补「仅由中心服全局 actor 线程读写」；方法体、日志键与对外 API 零改动。
- [ ] 2.2 销 5 条基线（51 → 46），适配 14 个既有语义锁共 24 处计数断言为 46；跑 central-server 定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [ ] 3.1 新增 `CentralRegistryContainerDemotionContractTest`：`#s1_registriesShallHoldNoConcurrentContainersAndBaselineShrunk` 断言 5 文件零 `ConcurrentHashMap` / `newKeySet`、基线 46 条且 5 个条目销项；`#s2_connectionThreadWritesShallGoThroughCommands` 断言 3 个 handler 零就地 service 调用、命令类/窄接口/接线在位、身份解析只在命令体；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 覆盖门禁判据与跨作用域门禁判据；DI 283 点、`refs=155` 由 `check_all.py` 输出复核。
- [ ] 3.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回 `ConcurrentHashMap` 或回添基线条目 → `S1_TRUE_RED exit=1`；恢复任一就地 `userStatusService` / `rankingService` / `userService` 调用 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 3.3 补证：`openspec validate confine-central-registry-containers --strict` exit=0；`git status --short` 确认未触碰其余登记文件、5 个 `.proto` 与任何门禁脚本判据；本地 commit（未 push）并记录 hash。
- [ ] 3.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 46 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `central-registry-container-demotion` 同步到主 spec，`openspec validate --specs` 通过。
- [ ] 3.5 归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型 / 构造器变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-confine-central-registry-containers/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- `GuildHandler` 为未接线示例实现，后续接线时 SHALL 先经具名命令收口 3 个同步成员方法。
- `AchievementManager` / `LeaderboardManager` / `TeamManager` 的 `ReadWriteLock` + 并发容器、`SceneServerRegistry` 的 `synchronized`、匹配态容器与其余 46 条基线按后续批次逐批销项。
