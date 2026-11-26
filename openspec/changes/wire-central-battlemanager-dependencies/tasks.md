# Tasks：wire-central-battlemanager-dependencies（登记态，待实施）

本 change 由 `enforce-di-contract-coverage` 的实证盘点派生，按用户 2026-11-26 裁定
「另开 change 登记，不静默放过」建立。以下为待实施清单，全部未勾选。

## 0. 缺口复核（实施前重做实证）

- [x] 0.1 复核四个持有方 `battleManager` 字段仍为零注入点（防止其它 change 已顺手接线）。
- [x] 0.2 复核 `CentralRuntimeBootstrap` 装配段仍未给三个 battle 相关 handler 调 `configure(...)`。
- [x] 0.3 复核运行日志里 `BATTLE_FLOW` / `BATTLE_FINISH` / `CreateBattleResponse` 仍 0 命中。

## 1. 先收口，再接线

- [x] 1.1 把三个 `@MessageHandler`（含批次 1 新发现的 `SyncAllBattleInfoHandler`）
  对 `BattleManager` 的写入封装为具名顶层 `Runnable` 实现类，经既有 `ActorCommandSink`
  → `RunnableCommand`（`ProcessGlobalCommand` 适配层）投递到全局 actor 串行执行；
  下行响应（如 `FinishBattleResponse`）SHALL 在 command 内发送，保持协议时序。
- [x] 1.2 确认 `CentralRuntimeBootstrap.close()` 的 `shutdownGraph()` 仍先于
  `battleManager.destroy()`，收口后不引入新的跨线程写。
- [x] 1.3 SHALL NOT 恢复 `ConcurrentHashMap` / `AtomicLong`；若确有跨线程边界，
  走 command 通道收口而非并发容器兜底。

## 2. 补齐依赖注入

- [x] 2.1 `MatchmakingService` 补 `BattleManager` 注入（构造器或显式 `configure`）。
- [x] 2.2 `FinishBattleHandler` / `CreateBattleResponseHandler` /
  `SyncAllBattleInfoHandler` 补注入，与 1.1 的 command 封装一并落地。
- [x] 2.3 `BattleReconciliationService` 补生产注入（当前仅测试 mock）。
- [x] 2.4 `CentralProcessGraphEntry` / `CentralRuntimeBootstrap` 装配段显式注入
  （`CentralHandlerConfiguration` 保持无参工厂，由启动壳统一 `configure`），
  SHALL NOT 用容器反查 / `getInstance()` / 反射字段注入。

## 3. 验证

- [x] 3.1 补 `MatchmakingService` 接线门禁 / 三个 handler 的 command 投递 / 对账服务的
  定向测试，覆盖建战成功 / 建战失败回滚 / FinishBattle 结算 / SS 对账差集清理。
- [ ] 3.2 真机 robot-client 全流程联调：登录 → 匹配 → 建战 → 选英雄 → 加载 →
  移动 / 技能 → 结算，抓取 `BATTLE_FLOW` / `BATTLE_FINISH` 运行日志作为实证。
  **【待确认】** AI 无法代跑真机，保留未勾选；SHALL NOT 写成「建战全链路已激活」。
- [x] 3.3 全量 `mvn clean test` + `python scripts/ci/check_all.py` +
  `openspec validate --changes` / `--specs` + `git diff --check`。
- [x] 3.4 本地 commit（不 push），按既有节奏待用户手动 push 后归档。

## 约束

- 本 change SHALL NOT 修改 `scripts/ci/check_di_contract_coverage.py` 的判据，
  SHALL NOT 向 `di_contract_allowlist.txt` 新增放行条目，SHALL NOT 改 `BattleManager`
  的契约声明与集合类型。
- 实证订正：`MatchmakingService.java` 是进程级 DI 构造点，补 `configure(...)` 后 SHALL
  同步 `implements ProcessService` 并按门禁 `STALE` 规则从 allowlist 销项 1 行（构造点变合规的
  正向销项，不属「改销项结果以放行」）；详见 `design.md`「DI 契约覆盖率门禁配套」。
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

## 验证证据（2026-11-26，批次 2/3/4）

### 代码落地

- 新增 3 个具名顶层 `Runnable` command，各自独立文件、无 lambda / 方法引用 / 匿名类：
  `FinishBattleCommand`（结算 + `FinishBattleResponse` 下行在 `run()` 内发送）、
  `CreateBattleResponseCommand`（成功 / 失败回滚）、`SyncAllBattleInfoCommand`（对账）。
- 三个 `@MessageHandler` 改为「反序列化 + 投递 command」，删除原有 null 短路与直接写入；
  `CentralProcessGraphEntry` 持有并暴露 `ActorCommandSink`（`getActorCommandSink()`），
  `CentralRuntimeBootstrap` 在 `graphEntry.initializeGraph()` 之后显式 `configure(...)` 注入
  三个 handler 与 `MatchmakingService`，并显式构造 `BattleReconciliationService` /
  `BattleIdGenerator` 完成生产注入。
- `MatchmakingService implements ProcessService`（seed 构造点合规化），
  `di_contract_allowlist.txt` 按 `STALE` 规则销项 1 行（58 → 57 条）；
  `check_di_contract_coverage.py` 判据与 `BattleManager` 契约声明 / 集合类型零改动。
- 1.2 复核：`close()` 的 `graphEntry.shutdownGraph()` 仍先于 `battleManager.destroy()`；
  1.3 SHALL NOT 恢复 `ConcurrentHashMap` / `AtomicLong`（`BattleManager` 保持 `HashMap` / `long`）。

### 定向测试与真红

- 新增 `BattleHandlerCommandDispatchTest`（4 用例：FinishBattle 投递 / 建战成功 /
  建战失败回滚 / SS 对账投递）与 `CentralBattleDependencyWiringTest`（1 用例：`start()`
  真实装配后四个持有方 + 命令通道 + 发号器全部非 null）：`4/0/0` + `1/0/0`。
- 既有定向回归：`CentralServerLayerContractTest` / `CentralRuntimeWiringTest` /
  `CentralProcessGraphSmokeTest` / `BattleReconciliationServiceTest` /
  `MatchmakingServiceCreateBattleTest` 全通过（`EXIT=0`）；
  `CentralServerLayerContractTest` 未因 `MatchmakingService implements ProcessService` 触发形态违规。
- 真红 4 点，破坏后对应 scenario 均 `RED_EXIT=1`：
  `R1` 去掉 command 投递改为直写 `BattleManager`；`R2` 反转 `CreateBattleResponseCommand`
  的 `if (ok)`；`R3` 删 `syncBattleHandler.configure(...)`；`R4` 删
  `matchmakingService.configure(...)`。恢复后 `GREEN_EXIT=0`，4 个文件字节级比对全部 `OK`。

### 全量门禁

- `mvn clean test`：`BUILD SUCCESS`，`1560` tests / `0` failures / `0` errors / `0` skipped
  （基线 1555 + 本轮 5 个新增用例）。
- `python scripts/ci/check_all.py`：9 步 `ALL CHECKS PASSED`（encoding / language /
  battle-no-lock / di-contract / hotswap-shape / hotswap-structural-diff / spotless /
  checkstyle / layer-contract）。
  - 第 6 步结构 diff 为 report 模式：`files=10 compared=7 changes=10`，
    含 `P1` 新增方法/字段 ×9 与 `P6` `MatchmakingService implements` 变更 ×1；
    按 `design.md` 合规表第 18 项，本次发布 **SHALL 走停服更新，SHALL NOT 走热更 patch**。
  - 第 4 步 `check_di_contract_coverage.py`：
    `points=88 compliant=20 exempt=11 allowlisted=57 changed=7 violations=0 stale=0`。
- 纯 Python 门禁单跑：encoding `0` / language `0` / hotswap-shape `--all` `0` /
  battle-no-lock `0` / di-contract `0` violations。
- `openspec validate --changes`：`7 passed, 0 failed`；
  `openspec validate --specs`：`125 passed, 0 failed`。
- `git diff --check`：CLEAN（仅 Git autocrlf 的 LF→CRLF 提示）。

### 【待确认】与越界登记

- 3.2 真机 robot-client 全流程联调未跑（AI 无法代跑），`BATTLE_FLOW` / `BATTLE_FINISH`
  运行日志实证留待人工；本 change SHALL NOT 写成「建战全链路已激活」。
- `MatchmakingService` 的上游匹配依赖（`matchMgr` / `userStatusService` /
  `centralServerConnector` / `sceneServerRegistry` / `battleIdGenerator` / `mapLogicCfgManager` /
  `heroOwnershipService`）仍零注入，`BattleManager.battleIdGenerator` 仍为 null，
  `createBattle` 上游链路在生产里不可达；全链路激活 SHALL 另开 change（见 `design.md`「越界登记」）。
- 无 C++ 语义变更，归档说明 SHALL 注明不同步对应服务器知识库。
- 本 change 保持 ACTIVE，本地 commit 不 push，待用户手动 push 后明确要求归档。
