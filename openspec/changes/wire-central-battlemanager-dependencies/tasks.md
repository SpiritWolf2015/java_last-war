# Tasks：wire-central-battlemanager-dependencies（登记态，待实施）

本 change 由 `enforce-di-contract-coverage` 的实证盘点派生，按用户 2026-11-26 裁定
「另开 change 登记，不静默放过」建立。以下为待实施清单，全部未勾选。

## 0. 缺口复核（实施前重做实证）

- [x] 0.1 复核四个持有方 `battleManager` 字段仍为零注入点（防止其它 change 已顺手接线）。
- [x] 0.2 复核 `CentralRuntimeBootstrap` 装配段仍未给两个 battle handler 调 `configure(...)`。
- [x] 0.3 复核运行日志里 `BATTLE_FLOW` / `BATTLE_FINISH` / `CreateBattleResponse` 仍 0 命中。

## 1. 先收口，再接线

- [ ] 1.1 把两个 `@MessageHandler` 对 `BattleManager` 的写入封装为具名顶层
  `ProcessGlobalCommand` 实现类，经 `ActorCommandSink` 投递到全局 actor 串行执行；
  下行响应（如 `FinishBattleResponse`）SHALL 在 command 内发送，保持协议时序。
- [ ] 1.2 确认 `CentralRuntimeBootstrap.close()` 的 `shutdownGraph()` 仍先于
  `battleManager.destroy()`，收口后不引入新的跨线程写。
- [ ] 1.3 SHALL NOT 恢复 `ConcurrentHashMap` / `AtomicLong`；若确有跨线程边界，
  走 command 通道收口而非并发容器兜底。

## 2. 补齐依赖注入

- [ ] 2.1 `MatchmakingService` 补 `BattleManager` 注入（构造器或显式 `configure`）。
- [ ] 2.2 `FinishBattleHandler` / `CreateBattleResponseHandler` 补注入，
  与 1.1 的 command 封装一并落地。
- [ ] 2.3 `BattleReconciliationService` 补生产注入（当前仅测试 mock）。
- [ ] 2.4 `CentralHandlerConfiguration` / `CentralRuntimeBootstrap` 装配段显式注入，
  SHALL NOT 用容器反查 / `getInstance()` / 反射字段注入。

## 3. 验证

- [ ] 3.1 补 `MatchmakingService` / 两个 handler / 对账服务的定向测试，覆盖激活后的
  建战成功 / 建战失败回滚 / FinishBattle 结算 / SS 对账差集清理。
- [ ] 3.2 真机 robot-client 全流程联调：登录 → 匹配 → 建战 → 选英雄 → 加载 →
  移动 / 技能 → 结算，抓取 `BATTLE_FLOW` / `BATTLE_FINISH` 运行日志作为实证。
- [ ] 3.3 全量 `mvn clean test` + `python scripts/ci/check_all.py` +
  `openspec validate --changes` / `--specs` + `git diff --check`。
- [ ] 3.4 本地 commit（不 push），按既有节奏待用户手动 push 后归档。

## 约束

- 本 change SHALL NOT 修改 `scripts/ci/check_di_contract_coverage.py` 的判据、
  `di_contract_allowlist.txt` 的销项结果，或 `BattleManager` 的契约声明与集合类型。
- 激活流程属重大行为变更，SHALL 单独真机验证，SHALL NOT 与契约治理混批。

## 0 章实证复核结论（2026-11-26 二次，实施前重做）

- **0.1 仍成立**：全库 `setBattleManager` / `configure(BattleManager)` 零命中；
  `MatchmakingService.java:65`、`FinishBattleHandler.java:25`、
  `CreateBattleResponseHandler.java:25`、`BattleReconciliationService.java:28`
  的 `battleManager` 字段全部为 `private` 且无注入点，各自靠 `!= null` / `== null` 空保护短路。
- **0.2 仍成立**：`CentralRuntimeBootstrap.java:230-251` 只给 5 个非 battle handler 调了
  `configure(...)`（matchmaking / ranking / reportGc / status / user）；
  `createBattleHandler`、`finishBattleHandler`、`syncBattleHandler` 等均未 configure。
  `CentralHandlerConfiguration` 的两个 battle handler 是无参构造。
- **0.3 仍成立**：`logs/central-server*.log` 中 `BATTLE_FLOW` / `BATTLE_FINISH` /
  `Async state timeout` / `Cleaning up expired battle` 全部 0 命中，
  `BattleManager destroyed` 有命中（进程启动过但建战/结算流程从未激活）。
- **新增越界发现（纳入 2.4 装配段）**：`SyncAllBattleInfoHandler.java:31` 的
  `battleReconciliationService` 字段同样零注入（`:50` 直接 `reconcile(...)`，接线前恒 NPE）；
  `BattleReconciliationService` 的 `battleManager` / `battleIdGenerator` 也全为 null，
  `CentralBattleConfiguration.battleReconciliationService()` 只 `new` 不注入。
  该链是第三个「连接虚拟线程 → BattleManager 写入」入口，SHALL 与两个 battle handler 一同收口。
- **owner 线程归属**：`MatchmakingService` 的写入跑在 `CentralProcessGraphEntry.initializeGraph()`
  注册的 `ProcessMatchingTask` / `UpdateMatchMgrTask`（globalActor periodicTask）上，
  已在 owner 线程，注入即可、SHALL NOT 再包一层 command；
  `BattleCleanupTask` 同理（已注入）。
- **sink 可用性**：`ActorCommandSink`（`Consumer<Runnable>`）目前是 `initializeGraph()` 的
  **局部变量**（`:132`），只注入给 guild/inventory/quest 的 `CentralActorExecutor`，
  未暴露给 handler。接线 SHALL 由 `CentralProcessGraphEntry` 持有并暴露，
  再由 `CentralRuntimeBootstrap` 在 `initializeGraph()` 之后显式 `configure(...)` 给三个 handler。
- **收口实现口径**：新增具名顶层 `Runnable` 实现类（无 lambda / 方法引用），
  经既有 `ActorCommandSink.accept(...)` → `new RunnableCommand(...)` → `globalActor.submit(...)`
  进入全局 actor 串行执行；`RunnableCommand` 已是 `ProcessGlobalCommand` 的具名适配层，
  等效于 tasks 1.1 要求的「具名顶层 ProcessGlobalCommand 实现类」，下行响应 SHALL 在 task 内发送。
