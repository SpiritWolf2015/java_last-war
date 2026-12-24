# Tasks

本 change 修正簇 C 的装配时序障碍并把 C2/C3 收口：心跳系统纳入 `@BattleScope` 图、委托在 `BattleGraphInitializer.initialize(session)` 接线，`BattleService` 接收本场上下文参数。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 心跳委托装配时序 | 1.1 / 1.2 / 4.1 | `BattlePhaseContextWiringContractTest#s1_heartbeatDelegateShallBeWiredAfterSessionExists` |
| S2 直接反查清零 | 2.1 / 2.2 / 3.1 / 4.1 | `BattlePhaseContextWiringContractTest#s2_battleServiceShallReceiveBattleContext` |
| S3 门禁与基线保持 | 4.2 / 5.1 | `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`（既有）+ `BattlePhaseContextWiringContractTest#s3_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核（已完成）

- [x] 0.1 实证 `BattleSessionRuntimeFactory:91-99` 在 `BattleSeed` 阶段 `new BattleHeartbeatTickSystem(battleService, battleInfo)` 并包成 `BattlePhaseHeartbeatDelegate`；`BattleSession` 要到 `factory.create(battleSeed)` → `BattleComponent.battleSession()` 后才存在，`BattleGraphInitializer:389-390` 才把 delegate 设到根对象。
- [x] 0.2 实证 `BattleGraphInitializer` 为 `@BattleScope` / `@Inject` 构造且 `initialize(BattleSession session)` 以参数接收根对象，`:335-336` 已有具名 delegate 构造先例；`BattleCapabilityBundle` 已提供 `getBattleInfo()` / `getFinishRules()` / `getMapNpcManager()`，`startBattle()` / `setBattleFinishSink()` 仍在 `BattleSession`。
- [x] 0.3 实证 `BattleService` 16 处直接反查（6 个 `private` phase 链方法 + 公开入口）、`BattleEntryAppService:109` 重连快照读点，以及 `BattlePhaseAppService` / `BattlePlayerStateMessageService` / `AiHeroSelectTickSystem` / `BattleServiceFinishSink` / `BattleEntryMessageService` 调用面。
- [x] 0.4 实证 `check_cross_scope_dependency.py` 按 `implements` 契约族判定跨族引用、`check_di_contract_coverage.py` 要求图构造对象声明作用域契约；`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|` 只减不增，故新增图组件 SHALL 只依赖无层次契约窄接口。
- [x] 0.5 复核 `process-global-actor` / `battle-state-datasource` / `battle-object-graph-composition` / `battle-single-track-di` / `cross-thread-dispatch-only` spec 已描述目标行为，本 change 不修改其 Requirement。

## 1. 子阶段 1：图装配时序（S1）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/`、`.../battle/system/`、`.../battle/di/`、`.../battle/manager/`。实证调整：`BattleService` 源码有 20+ 处 `session.*` 用法（`getCapabilityBundle()` 占多数，另含 `startBattle` / `setBattleFinishSink` / `getRandomSeed` / `notifyCurCp` / `getReconnectSnapshotService`），`BattlePhaseContextAccess` / `*Impl` 的方法集需按这些用法逐项细化，延后到子阶段 2；本子阶段只落地 `BattlePhaseTickSink` 一条窄接口并让心跳系统经 `BattleSeed` 取得本场入参，装配时序障碍已消除。新增文件一顶层类型、A10 无嵌套 / 匿名 / lambda / 方法引用 / switch、≤2000 / 200 有效行。

- [x] 1.1 新增 `process/BattlePhaseTickSink.java`（窄接口、无层次契约，`void advanceBattlePhase(BattleInfo, long)`，由 `BattleService implements`；context 参数留子阶段 2 随 `BattlePhaseContextAccess` 一并落地）；`ProcessSingletonModule` 加 `@Provides @Singleton` 转发同一 `BattleService` 实例；验证 `check_hotswap_shape.py --all`、`check_java_size.py --all`、`check_layer_hygiene.py --all` 通过。
- [x] 1.2 改 `battle/system/BattleHeartbeatTickSystem.java`（`@BattleScope` + `@Inject` 构造，`implements InBattleService`，注入 `BattlePhaseTickSink` / `BattleSeed`（本场入参），SHALL NOT 直接持有 `BattleService`）；改 `battle/di/BattleSeed.java` 删除 `heartbeatTickDelegate` 字段与 12 参构造器最后一参（保留 6 参测试构造，类级 Javadoc 同步）；改 `battle/manager/BattleSessionRuntimeFactory.java` 删除 delegate / 心跳系统构造与 seed 传参；验证：`python scripts/ci/check_di_contract_coverage.py`、`python scripts/ci/check_cross_scope_dependency.py --self-test` 与 `mvn -q -pl common -Dtest=CrossScopeDependencyContractTest test` 通过，SHALL NOT 抬高 `cross_scope_dependency_allowlist.txt` 计数。
- [x] 1.3 改 `battle/di/BattleGraphInitializer.java`（`@Inject` 构造器加 `BattleHeartbeatTickSystem`，`applyRuntimeParameters(session)` 在 session 已存在时 `new BattlePhaseHeartbeatDelegate(heartbeatTickSystem)` 并 `session.setHeartbeatTickDelegate(...)`，沿用 `:335-336` 先例）与 `battle/di/BattleComponent.java`（按需加出口 `battleHeartbeatTickSystem()`）；`battle/manager/BattlePhaseHeartbeatDelegate.java` 保持具名顶层类 / `LongConsumer` 形态；验证：`mvn -q -pl scene-server -Dtest=BattleHeartbeatTickSystemTest,CreateBattleThreadStartOrderTest,BattleActorRuntimeTest test` 绿，`python scripts/ci/check_cross_thread_dispatch.py` 与 `python scripts/ci/check_all.py` 第 13 步通过（投递点仍落在已登记文件内，SHALL NOT 新增投递调用点文件）。
- [x] 1.4 补 S1 语义锁 `scene-server/src/test/java/.../process/BattlePhaseContextWiringContractTest.java` 的 `#s1_heartbeatDelegateShallBeWiredAfterSessionExists`：断言 factory 零 `new BattleHeartbeatTickSystem`、`BattleSeed` 零 `heartbeatTickDelegate`、图初始化器在 `applyRuntimeParameters` 内设置委托；验证真红：把委托构造改回 `BattleSessionRuntimeFactory` 的 `BattleSeed` 阶段后该测试 SHALL FAIL，字节级恢复后 GREEN，记录两次输出。
- [x] 1.5 子阶段 1 验收（证据：`mvn -q -pl scene-server -DskipTests compile` exit=0、`BattleHeartbeatTickSystemTest` / `CreateBattleThreadStartOrderTest` / `BattleActorRuntimeTest` / 语义锁定向测试 exit=0、`python scripts/ci/check_all.py` 14/14 exit=0；本地 commit 待本批提交）：`mvn -q -pl scene-server -Dtest=BattleHeartbeatTickSystemTest,CreateBattleThreadStartOrderTest,BattleActorRuntimeTest,BattlePhaseContextWiringContractTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 2. 子阶段 2：phase 链私有方法上下文参数化（S2）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/`；`BattleService.java` 单一顶层类型 `BattleService`、`ProcessService`，A10 合规、≤2000 / 200 有效行；只替换取数来源，原有业务逻辑、参数校验与日志键逐字保留。

- [ ] 2.1 改 `process/BattleService.java`：`advanceBattlePhase(BattleInfo, long)` 增加 `BattlePhaseContextAccess context` 参数（`BattlePhaseTickSink` 接口实现），并把 context 透传给 `handleLoadingPhase` / `handleInProgressPhase` / `finishBattle` / `broadcastBattleResult` / `reportFinishBattleToCentral` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` 等私有方法；把这些方法内的 `enhancedBattleSessionManager.getBattleSession(...)` 替换为 `context` 提供的能力域；`BattleServiceFinishSink` 在 `bootstrapBattleWorldIfNeeded` 构造时携带 context，SHALL NOT 改 `BattleFinishSink` 接口签名；验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_layer_hygiene.py --all` 通过。
- [ ] 2.2 补 S2 语义锁 `#s2_battleServiceShallReceiveBattleContext`（首版只断言 phase 链私有方法内零 `enhancedBattleSessionManager.getBattleSession`）；验证真红：把 `finishBattle` 改回 `enhancedBattleSessionManager.getBattleSession(...)` 后该测试 SHALL FAIL，字节级恢复后 GREEN，记录两次输出；`mvn -q -pl scene-server -Dtest=BattleServiceSelectRunePhaseTest,BattleStateDurationTest,BattlePhaseContextWiringContractTest test` 绿。
- [ ] 2.3 子阶段 2 验收：`python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 3. 子阶段 3：公开入口、调用面与管理器字段退场（S2）

- [ ] 3.1 改 `process/BattleService.java` 其余 10 处读点（`joinBattle` / `findBattleForEnter` / `getBattleInfo` / `getUserBattle` / `handlePlayerDisconnection` / `trySelectHero` / `finishBattleById` / `getActiveBattleCount` / `getPlayerBattleStats` 等）：按 D3 由调用方传本场上下文；删除 `EnhancedBattleSessionManager` 字段与构造参数，同步改 `SceneServiceConfiguration` / `SceneRuntimeBootstrap` 装配点；SHALL NOT 在本文件 / 新文件新增 `offerCommand` / `submitCommand` / `executeInBattle` 投递调用点（线程来源：投递点仍须落在 `cross_thread_dispatch_allowlist.txt` 已登记文件内）；验证：`python scripts/ci/check_cross_thread_dispatch.py` 与 `python scripts/ci/check_all.py` 第 13 步通过。
- [ ] 3.2 改 `battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java`、`battle/system/AiHeroSelectTickSystem.java`、`battle/service/BattleServiceFinishSink.java`、`process/BattleEntryAppService.java`、`battle/entry/BattleEntryMessageService.java` 等调用面，用已有 `capabilityBundle` / `runtimeState` 或 `execute(BattleSession)` 的 session 适配传入 context；同步改 `BattleServiceSelectRunePhaseTest` / `BattleStateDurationTest` 等测试桩（`when(mgr.getUserBattleInfo(...))` 改为本场 `BattleInfo` 桩）；验证：定向测试集与第 11 / 14 步门禁绿，`cross_scope_dependency_allowlist.txt` 若计数下降 SHALL 同步下调（SHALL NOT 追加 / 抬高）。
- [ ] 3.3 把 S2 语义锁扩展为覆盖 `process/BattleService.java` 全文零注册表读方法调用；验证真红：把任一公开方法改回 `enhancedBattleSessionManager.getBattleInfo(...)` 后 SHALL FAIL，字节级恢复后 GREEN。
- [ ] 3.4 子阶段 3 验收：`mvn -q -pl scene-server -Dtest=BattleServiceSelectRunePhaseTest,BattleStateDurationTest,BattleServiceFinishRulesTest,CreateBattleThreadStartOrderTest,BattlePhaseContextWiringContractTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 4. 子阶段 4：C3 重连快照与语义锁收尾（S2 / S3）

- [ ] 4.1 改 `process/BattleEntryAppService.java` 重连分支（`:109`）：`getBattleSession(battleId)` SHALL 由 `BattleEntryMessageService`（`@BattleScope`，battle 线程）传入的本场上下文 / 能力域窄接口替代，SHALL NOT 在进程级 service 内反查；验证 `mvn -q -pl scene-server -Dtest=CreateBattleThreadStartOrderTest,BattleServiceEnterBattleMissingTest test` 与第 13 步门禁绿。
- [ ] 4.2 补齐 `BattlePhaseContextWiringContractTest#s3_gatesAndBaselinesShallStayIntact`：断言 `check_cross_thread_dispatch.py` 判据字符串、两份基线 8 / 85 条、`check_all.py` 步骤数与 `BattleService|6|0|` 只减不增；验证真红（三处，各记录 FAIL / GREEN 两次输出）：往 `cross_thread_dispatch_allowlist.txt` 追加条目、抬高 `cross_scope_dependency_allowlist.txt` 计数、把 `check_cross_thread_dispatch.py` 的 `UNDECLARED_DISPATCH` 判据改空；三处 SHALL 分别令既有语义锁或对应方法 FAIL，字节级恢复后 GREEN。
- [ ] 4.3 子阶段 4 验收：`mvn -q -pl scene-server -Dtest=BattlePhaseContextWiringContractTest,CreateBattleThreadStartOrderTest,BattleMessageParserTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 5. 集成回归（仅集成检查）

- [ ] 5.1 全量回归：`mvn -q -pl scene-server test` 与 `mvn -q test`（8 模块）在同一 commit 上跑；勾选时记录证据：完整命令、退出码、用例数与该 commit hash；`python scripts/ci/check_all.py` 全 14 步同树通过；`openspec validate wire-battle-phase-context-into-di-graph --strict` 通过。
- [ ] 5.2 复核「不静默扩范围」：`git status --short` 与 `git diff --name-only origin/main` 确认未触碰 `BattleSessionRegistry` 三字段、`thread_ownership_allowlist.txt` 85 条、`UserNetRegistry` / `GateServerManager` 与任何门禁脚本判据；`python scripts/ci/check_hotswap_structural_diff.py` 报告 P1/P6 结构变更并确认按停服更新发布；归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

## Workflow follow-up

- 本 change 验收完成后按项目节奏归档，并由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`（含本 change 未动的 `getUserNetInfo` 2 处）、批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位另开批次；「基线到期 / 批次判据」门禁增强另开 change。
