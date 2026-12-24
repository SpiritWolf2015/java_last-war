# Tasks

本 change 是「战斗会话注册表分批销项」路线图的**簇 C**：消除 `BattleService` 16 处直接反查、解析链死代码与重连快照读点，为批 C 的容器降级销项清除最后一个前置条件。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 直接反查清零 | 2.1 / 2.2 / 3.2 | `BattleServiceContextOwnershipContractTest#s1_battleServiceShallReceiveBattleContext` |
| S2 解析链死代码退场 | 1.1 / 1.2 | `BattleServiceContextOwnershipContractTest#s2_deadParserChainShallBeRemoved` |
| S3 门禁与基线保持 | 3.3 / 4.1 | `CrossThreadDispatchContractTest`（既有）+ `BattleServiceContextOwnershipContractTest#s3_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核（已完成）

- [x] 0.1 全库实测 `BattleService.java` 16 处对 `BattleSessionRegistry` 的直接反查（1460 行、`ProcessService`、由 `SceneServiceConfiguration` 显式装配），另 2 处 `getUserNetInfo` 属 `UserNetRegistry`（归批 D）。
- [x] 0.2 实证 `BattleMessageParser.extractBattleIdFromMessage` 生产零调用点、仅 `BattleMessageParserTest` 4 处测试调用；`battleIdResolvers` / `UserBattleIdResolver` / `CreateBattleBattleIdResolver` / `resolveBattleIdByUser` 为仅测试存活死代码；装配点在 `SceneRuntimeConfiguration:63`。
- [x] 0.3 实证 `BattleEntryAppService:109` 重连快照读点、`BattleEntryMessageService` 为 `@BattleScope` `InBattleService`（调用链已在 battle 线程）；簇 B 已验证 battle 组件可用 `capabilityBundle.getBattleInfo()` / `runtimeState.getBattleInfo()`。
- [x] 0.4 实证 `cross_thread_dispatch_allowlist.txt` 8 条、`thread_ownership_allowlist.txt` 85 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|`；`CrossThreadDispatchContractTest` 与 `CrossScopeDependencyContractTest` 锁定判据与真实仓库零违规。
- [x] 0.5 复核 `process-global-actor` / `battle-state-datasource` / `battle-context-lookup-elimination` / `cross-thread-dispatch-only` spec 已描述目标行为，本 change 不修改其 Requirement。

## 1. 子阶段 C1：解析链死代码（S2）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/util/` 与 `.../config/`、`src/test/.../util/`。

- [x] 1.1 改 `util/BattleMessageParser.java`（单一顶层类型 `BattleMessageParser`、`ProcessService`，A10 无嵌套 / 匿名 / lambda / 方法引用 / switch；改动 SHALL NOT 抬高有效行数）：删除 `battleIdResolvers` 字段、`extractBattleIdFromMessage`、`resolveBattleIdByUser` 与 `EnhancedBattleSessionManager` 字段 / 构造参数，保留 `userIdResolvers` 表驱动的 `CreateBattleUserIdResolver` / `NullUserIdResolver`；删除 `util/UserBattleIdResolver.java`、`util/CreateBattleBattleIdResolver.java`；改 `config/SceneRuntimeConfiguration.java` 的 `battleMessageParser(...)` 构造点；验证 `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_cross_thread_dispatch.py` 通过。
- [x] 1.2 改 `scene-server/src/test/java/.../util/BattleMessageParserTest.java`：移除 4 个 `extractBattleIdFromMessage` 相关用例与 `getUserBattleInfo` 桩，保留 `extractUserIdFromMessage` 用例；补 S2 语义锁 `BattleServiceContextOwnershipContractTest#s2_deadParserChainShallBeRemoved`（断言生产源码无 `battleIdResolvers` / `resolveBattleIdByUser` / `EnhancedBattleSessionManager`）；验证真红：恢复 `resolveBattleIdByUser` 后该测试 SHALL FAIL，字节级恢复后 GREEN，记录两次输出；`mvn -q -pl scene-server -Dtest=BattleMessageParserTest,BattleServiceContextOwnershipContractTest test` 绿。
- [x] 1.3 子阶段 C1 验收：`python scripts/ci/check_all.py` 全 14 步 + 1.2 定向测试；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 2. 子阶段 C2：`BattleService` 上下文参数化（S1）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/` 与 `.../battle/`；各文件保持单一顶层类型、A10 合规、≤2000 / 200 有效行；只替换取数来源，原有业务逻辑、参数校验与日志键逐字保留。

- [ ] 2.1 改 `process/BattleService.java` 中**已带 `BattleInfo battle` 参数**的 6 个方法（`handleInProgressPhase` / `finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded`）：把 `enhancedBattleSessionManager.getBattleSession(...)` 改为由调用方补传的本场 `BattleCapabilityBundle` / `BattleSession` 参数；同步改 `battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java`、`battle/service/BattleServiceFinishSink.java`、`battle/system/AiHeroSelectTickSystem.java` 等调用点，传入已有 `capabilityBundle` / `runtimeState` 或 `execute(BattleSession session)` 的 session；验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_layer_hygiene.py --all`、`python scripts/ci/check_cross_scope_dependency.py --self-test` 与 `mvn -q -pl common -Dtest=CrossScopeDependencyContractTest test` 通过，`cross_scope_dependency_allowlist.txt` 若计数下降 SHALL 同步下调（SHALL NOT 追加 / 抬高）。
- [ ] 2.2 改 `process/BattleService.java` 其余 10 处读点（`joinBattle` / `findBattleForEnter` / `getBattleInfo` / `getUserBattle` / `handlePlayerDisconnection` / `trySelectHero` / `finishBattleById` / `getActiveBattleCount` / `getPlayerBattleStats` 等）：同 D2 口径由调用方传本场上下文；同步改 `process/BattleEntryAppService.java`、`battle/entry/BattleEntryMessageService.java` 等调用点与 `BattleServiceSelectRunePhaseTest` / `BattleStateDurationTest` 等测试桩（`when(mgr.getUserBattleInfo(...))` 改为本场 `BattleInfo` 桩）；SHALL NOT 在本文件 / 新文件新增 `offerCommand` / `submitCommand` / `executeInBattle` 投递调用点（线程来源：投递点仍须落在 `cross_thread_dispatch_allowlist.txt` 已登记文件内）；验证：`python scripts/ci/check_cross_thread_dispatch.py` 与 `python scripts/ci/check_all.py` 第 13 步通过。
- [ ] 2.3 补 S1 语义锁 `#s1_battleServiceShallReceiveBattleContext`：静态断言 `process/BattleService.java` 与 `process/BattleEntryAppService.java` 零 `enhancedBattleSessionManager.getBattleInfo` / `getBattleSession` / `getUserBattleInfo` / `getActiveBattleCount` 调用；验证真红：把 `BattleService` 任一方法改回 `enhancedBattleSessionManager.getBattleSession(...)` 后该测试 SHALL FAIL，字节级恢复后 GREEN，记录两次输出。
- [ ] 2.4 子阶段 C2 验收：`mvn -q -pl scene-server -Dtest=BattleServiceSelectRunePhaseTest,BattleStateDurationTest,BattleServiceFinishRulesTest,CreateBattleThreadStartOrderTest,BattleServiceContextOwnershipContractTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 3. 子阶段 C3：重连快照与语义锁收尾（S1 / S3）

- [ ] 3.1 改 `process/BattleEntryAppService.java` 重连分支：`:109` 的 `getBattleSession(battleId)` SHALL 由 `BattleEntryMessageService`（`@BattleScope`，battle 线程）传入的本场上下文 / 能力域窄接口替代，SHALL NOT 在进程级 service 内反查；验证 `mvn -q -pl scene-server -Dtest=CreateBattleThreadStartOrderTest,BattleServiceEnterBattleMissingTest test` 与第 13 步门禁绿。
- [ ] 3.2 补齐 `BattleServiceContextOwnershipContractTest` 的 `#s3_gatesAndBaselinesShallStayIntact`：断言 `check_cross_thread_dispatch.py` 判据字符串、两份基线 8 / 85 条与 `check_all.py` 步骤数；验证真红（三处，各记录 FAIL / GREEN 两次输出）：往 `cross_thread_dispatch_allowlist.txt` 追加一条新条目、把 `check_cross_thread_dispatch.py` 的 `UNDECLARED_DISPATCH` 判据改空、往 `thread_ownership_allowlist.txt` 追加条目；三处 SHALL 分别令 `CrossThreadDispatchContractTest` 或对应语义锁方法 FAIL，字节级恢复后 GREEN。
- [ ] 3.3 子阶段 C3 验收：`mvn -q -pl scene-server -Dtest=BattleServiceContextOwnershipContractTest,CreateBattleThreadStartOrderTest,BattleMessageParserTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 4. 集成回归（仅集成检查）

- [ ] 4.1 全量回归：`mvn -q -pl scene-server test` 与 `mvn -q test`（8 模块）在同一 commit 上跑；勾选时记录证据：完整命令、退出码、用例数与该 commit hash；`python scripts/ci/check_all.py` 全 14 步同树通过；`openspec validate eliminate-battle-service-registry-reads --strict` 通过。
- [ ] 4.2 复核「不静默扩范围」：`git status --short` 与 `git diff --name-only origin/main` 确认未触碰 `BattleSessionRegistry` 三字段、`thread_ownership_allowlist.txt` 85 条、`UserNetRegistry` / `GateServerManager` 与任何门禁脚本判据；`python scripts/ci/check_hotswap_structural_diff.py` 报告 P1/P6 结构变更并确认按停服更新发布；归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

## Workflow follow-up

- 簇 C 验收完成后按项目节奏归档本 change，并由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`（含本 change 未动的 `getUserNetInfo` 2 处）、批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位另开批次；「基线到期 / 批次判据」门禁增强另开 change。
