# Tasks

本 change 是「战斗会话注册表分批销项」路线图批 B 的**簇 A+B 交付批次**：消除 battle 内经进程级 service 间接反查注册表、删除死代码并经 `STALE` 销 1 条 `cross_thread_dispatch_allowlist.txt` 条目（9 → 8）。apply 阶段实证后用户裁定收敛归档，簇 C（`BattleService` 18 处直接读点与解析链）另开 change。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 battle 内间接反查清零 | 2.1 / 3.1 | `BattleContextLookupEliminationContractTest#s1_battleCodeShallNotLookUpProcessRegistry` |
| S2 第 13 步判据与语义锁不变 | 1.2 / 3.1 | `CrossThreadDispatchContractTest`（既有 S1/S2/S3）+ `BattleContextLookupEliminationContractTest#s2_dispatchGateJudgementShallStayIntact` |
| S3 死代码与基线同步退场 | 1.1 / 3.1 | `BattleContextLookupEliminationContractTest#s3_deadLookupCodeShallBeRemovedWithItsBaseline` |

## 0. 实施前实证复核

- [x] 0.1 全库实测 `BattleService.java` 18 处、`BattleEntryAppService` 2 处、`BattleMessageParser` 1 处读点，以及 `battle/*` 13 处 `battleService.getUserBattle(userId)` 间接调用面；`BattleService.java` 1460 行、`ProcessService`。
- [x] 0.2 实证 `.handlePlayerDisconnect(` 全库零命中，`BattleEntryAppService.handlePlayerDisconnect` 为死代码且是 `cross_thread_dispatch_allowlist.txt` 中 `BattleEntryAppService|cross-thread|1` 的唯一投递点。
- [x] 0.3 实证 `check_cross_thread_dispatch.py` 的 `UNDECLARED_DISPATCH` / `CALLS_INCREASE` / `STALE` 硬判据、`CrossThreadDispatchContractTest#scenarioS2_gateKeepsFullJudgement` 与 `cross-thread-dispatch-only` spec 的「只减不增」Requirement，据此把归档路线图的「基线口径调整」订正为「不改判据、只经 STALE 销项」。
- [x] 0.4 复核 `process-global-actor` / `battle-state-datasource` / `scene-inbound-global-actor-dispatch` spec 已描述目标行为，本 change 不修改其 Requirement。
- [x] 0.5 簇 C 实证：`BattleService` 18 处读点分散 13 个方法、6 个已带 `BattleInfo` 参数仍反查 `BattleSession`，涉及十余个调用点与一批测试桩；用户裁定收敛为簇 A+B 归档、簇 C 另开 change。

## 1. 子阶段 1：簇 A 死代码与基线销项（S3）

- [x] 1.1 改 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/BattleEntryAppService.java`（单一顶层类型 `BattleEntryAppService`、`ProcessService`，scope=process、owner=全局 actor 线程；A10 无嵌套 / 匿名 / lambda / 方法引用 / switch；改动未抬高有效行数）：删除 `handlePlayerDisconnect` 死方法及其 `getBattleSession` / `offerCommand` 调用点，清理不再使用的 import；验证 `check_hotswap_shape.py`、`check_java_size.py --all`、`check_thread_ownership_no_lock.py --self-test` 通过。
- [x] 1.2 销项 `scripts/ci/cross_thread_dispatch_allowlist.txt`：删除 `BattleEntryAppService|cross-thread|1` 1 条（9 → 8），SHALL NOT 删除其它条目、SHALL NOT 修改判据或抬高 `calls`；验证：`check_cross_thread_dispatch.py` 输出 `allowlist=8 ... violations=0`，`check_all.py` 第 13 步通过，`mvn -q -pl common -Dtest=CrossThreadDispatchContractTest test` exit=0。
- [x] 1.3 子阶段 1 验收：`mvn -q -pl scene-server -Dtest=BattleServiceEnterBattleMissingTest,BattleMessageParserTest test` exit=0、`python scripts/ci/check_all.py` 14/14 exit=0；本地 commit `2627bd92`（未 push）。

## 2. 子阶段 2：簇 B battle 内调用面（S1）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/`（battle 作用域，owner=每 battle 的 `BattleActorRuntime` 虚拟线程）；各文件保持单一顶层类型、A10 合规、≤2000 / 200 有效行。

- [x] 2.1 改 `battle/combat/BattleCombatAppService.java`、`battle/move/BattleMovementMessageService.java`、`battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java` 共 13 处 `battleService.getUserBattle(...)` 调用面：改为由 `@BattleScope` 图注入的本场 `BattleInfo` 只读视图（`capabilityBundle.getBattleInfo()` / `runtimeState.getBattleInfo()`），`BattleMovementMessageService` 改注入 `BattleCapabilityBundle`；适配 6 个定向测试的 stub（真实 bundle 用 `runtimeState.setBattleInfo` 注入）；`cross_scope_dependency_allowlist.txt` 的 `BattleService` 计数按只减不增下调 8 → 6（STALE_COUNTS）；验证 `check_hotswap_shape.py`、`check_java_size.py --all`、`check_layer_hygiene.py --all`、`check_cross_scope_dependency.py --self-test`、`mvn -q -pl common -Dtest=CrossScopeDependencyContractTest test` 与 6 个定向测试类全绿。
- [x] 2.2 补 S1 语义锁 `scene-server/src/test/java/.../process/BattleContextLookupEliminationContractTest.java` 的 `#s1_battleCodeShallNotLookUpProcessRegistry`（簇 B 范围：4 个 `battle/*` 文件零 `battleService.getUserBattle`）；验证 `mvn -q -pl scene-server -Dtest=BattleContextLookupEliminationContractTest test` exit=0。
- [x] 2.3 子阶段 2 验收：`mvn -q -pl scene-server -Dtest=MoveGateTest,BattleCombatAppServiceTargetingTest,AltarTest,GuideStepTest,PhaseBridgeTest,GoodsAbsorbTest,BattleContextLookupEliminationContractTest test` exit=0、`python scripts/ci/check_all.py` 14/14 exit=0；本地 commit `65d31471`（未 push）。

## 3. 语义锁与最终验证

- [x] 3.1 三个语义锁方法（S1/S2/S3）真红验证：`BASELINE_GREEN exit=0`；把 `BattleCombatAppService` 改回 `battleService.getUserBattle(...)` → `S1_TRUE_RED exit=1`；往基线追加一条新条目 → `S2_TRUE_RED exit=1`；恢复 `handlePlayerDisconnect` 字样 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。
- [x] 3.2 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（第 13 步 `allowlist=8 violations=0`、第 14 步 `violations=0`）、`openspec validate eliminate-scene-registry-lookups --strict` exit=0；`git status --short` 确认未触碰 `BattleSessionRegistry` 三字段、`thread_ownership_allowlist.txt` 85 条、`UserNetRegistry` / `GateServerManager` 与任何门禁脚本判据。

## Workflow follow-up

- 归档后由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- 簇 C（另开 change）：`BattleService` 18 处直接读点、`BattleEntryAppService` 重连 1 处、`BattleMessageParser` / `UserBattleIdResolver` 解析链收口。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`、批 E `GateServerManager`、批 F+ 其它模块基线；「基线到期 / 批次判据」门禁增强另开 change。
- 归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
