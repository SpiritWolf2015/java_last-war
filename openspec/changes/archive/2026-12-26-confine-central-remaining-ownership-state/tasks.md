# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证基线 46 条 = 16 条框架合法边界 + 30 条可销项；8 个目标条目均为 `|process|`，未登记契约作用域基线；`java_size_allowlist.txt` 的 1 条 central 登记与本批无关。
- [x] 0.2 实证 2 个连接线程就地写入点（`SsAskRegisteHandler.register`、`SsToCsHeartbeatHandler.touchPing`），其余 14 处注册表读写均在既有命令 / 周期任务内；`AchievementManager` 10 个调用点在结算命令体与启动期；`MatchRoomNomal` / `MatchTeam` 构造与 `stoppedPlayers` 读写全在 `MatchMgr.update()` tick 与匹配命令内；4 个示例实现只有 `src/test` 引用。
- [x] 0.3 实证中心服命令化骨架与 `CentralRuntimeBootstrap` 的 `configureCommandSink` 接线形态；`RankingCommand` / `RankingOwnerSink` 语义锁模板；`check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES` 不含 `commandSink.accept`。
- [x] 0.4 跑 `python scripts/ci/check_all.py` 全 14 步 exit=0 作基线：第 3 步 46 条、第 4 步 DI 283 点、第 13 步投递 8 条、第 14 步 `refs=155`；既有语义锁断言「线程归属基线 46 条」共 15 文件 / 26 处。

## 1. 子阶段 1：2 个 SS handler 注册表写入命令化（S2）

- [x] 1.1 新增 `SceneServerRegisterCommand` / `SceneServerPingCommand`；`SsAskRegisteHandler` / `SsToCsHeartbeatHandler` 各加 `configureCommandSink(Consumer<Runnable>)`，把 `sceneServerRegistry.register` / `touchPing` 改为 `commandSink.accept(new XxxCommand(...))`；`CentralRuntimeBootstrap` 在图初始化后接线；会话级 `SceneServerIdentity` 与回包保持在连接线程。
- [x] 1.2 跑 central-server 定向测试（含既有引导语义锁）与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：8 个文件并发保护降级与销 8 条基线（S1）

- [x] 2.1 8 个文件去除 `ReadWriteLock` / `.lock()` / `.unlock()` / `synchronized` 块、`ConcurrentHashMap` → `HashMap`、`CopyOnWriteArrayList` → `ArrayList`、`Collections.synchronizedSortedSet` → `TreeSet`、`AtomicLong` / `static AtomicInteger` → 普通 `long` / `static int`；删对应 import，字段注释补「仅由中心服全局 actor 线程读写」；方法体业务逻辑、日志键与对外 API 零改动。
- [x] 2.2 销 8 条基线（46 → 38），适配 15 个既有语义锁共 26 处计数断言为 38；跑 central-server 定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [x] 3.1 新增 `CentralRemainingOwnershipContractTest`：`#s1_eightFilesShallHoldNoConcurrentProtectionAndBaselineShrunk` 断言 8 文件零违规 API、基线 38 条且 8 个条目销项；`#s2_connectionThreadWritesShallGoThroughCommands` 断言 2 个 handler 零就地 `sceneServerRegistry` 写、命令类与 bootstrap 接线在位；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 覆盖门禁判据与跨作用域门禁判据；DI 283 点、`refs=155` 由 `check_all.py` 输出复核。
- [x] 3.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回并发容器 / 锁或回添基线条目 → `S1_TRUE_RED exit=1`；恢复任一就地 `sceneServerRegistry.register/touchPing` 调用 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [x] 3.3 补证：`openspec validate confine-central-remaining-ownership-state --strict` exit=0；`git status --short` 确认未触碰其余登记文件、5 个 `.proto` 与任何门禁脚本判据；本地 commit（未 push）并记录 hash。
- [x] 3.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 38 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `central-remaining-ownership-demotion` 同步到主 spec，`openspec validate --specs` 通过。
- [x] 3.5 归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型 / 静态字段形态变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-confine-central-remaining-ownership-state/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- `LeaderboardManager` / `TeamManager` / `Team` / `BattleMatchmaker` 仍为未接线示例实现（只有测试引用），后续接线时 SHALL 先确认调用面落在全局 actor 线程，SHALL NOT 回添并发保护。
- 其余 38 条基线（含 16 条框架合法边界）与 `GuildHandler` 未接线示例实现按后续批次逐批销项。
