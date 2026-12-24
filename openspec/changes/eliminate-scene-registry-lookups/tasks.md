# Tasks

本 change 是「战斗会话注册表分批销项」路线图的批 B：消除战斗内经进程级注册表反查上下文，并经 `STALE` 销 1 条 `cross_thread_dispatch_allowlist.txt` 条目（9 → 8）。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 反查点清零 | 2.2 / 3.2 / 4.1 | `BattleContextLookupEliminationContractTest#s1_battleCodeShallNotLookUpProcessRegistry` |
| S2 第 13 步判据与语义锁不变 | 1.2 / 4.1 | `CrossThreadDispatchContractTest`（既有 S1/S2/S3）+ `BattleContextLookupEliminationContractTest#s2_dispatchGateJudgementShallStayIntact` |
| S3 死代码与基线同步退场 | 1.1 / 4.1 | `BattleContextLookupEliminationContractTest#s3_deadLookupCodeShallBeRemovedWithItsBaseline` |

## 0. 实施前实证复核（已完成）

- [x] 0.1 全库实测 `BattleService.java` 18 处、`BattleEntryAppService` 2 处、`BattleMessageParser` 1 处读点，以及 `battle/*` 14 处 `battleService.getUserBattle(userId)` 间接调用面；`BattleService.java` 1460 行、`ProcessService`。
- [x] 0.2 实证 `.handlePlayerDisconnect(` 全库零命中，`BattleEntryAppService.handlePlayerDisconnect` 为死代码且是 `cross_thread_dispatch_allowlist.txt` 中 `BattleEntryAppService|cross-thread|1` 的唯一投递点。
- [x] 0.3 实证 `check_cross_thread_dispatch.py` 的 `UNDECLARED_DISPATCH` / `CALLS_INCREASE` / `STALE` 硬判据、`CrossThreadDispatchContractTest#scenarioS2_gateKeepsFullJudgement` 与 `cross-thread-dispatch-only` spec 的「只减不增」Requirement，据此把归档路线图的「基线口径调整」订正为「不改判据、只经 STALE 销项」。
- [x] 0.4 复核 `process-global-actor` / `battle-state-datasource` / `scene-inbound-global-actor-dispatch` spec 已描述目标行为，本 change 不修改其 Requirement。

## 1. 子阶段 1：簇 A 死代码与基线销项（S3）

- [x] 1.1 改 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/BattleEntryAppService.java`（单一顶层类型 `BattleEntryAppService`、`ProcessService`，scope=process、owner=全局 actor 线程；A10 无嵌套 / 匿名 / lambda / 方法引用 / switch；改动 SHALL NOT 抬高有效行数）：删除 `handlePlayerDisconnect` 死方法及其 `getBattleSession` / `offerCommand` 调用点，并清理因此不再使用的 import；验证 `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_thread_ownership_no_lock.py --self-test` 通过。
- [x] 1.2 销项 `scripts/ci/cross_thread_dispatch_allowlist.txt`：删除 `scene-server/.../process/BattleEntryAppService.java|cross-thread|1|...` 1 条（9 → 8），SHALL NOT 删除其它条目、SHALL NOT 修改 `check_cross_thread_dispatch.py` 判据或抬高 `calls`；验证：`python scripts/ci/check_cross_thread_dispatch.py` 输出 `allowlist=8 ... violations=0`，`python scripts/ci/check_all.py` 第 13 步通过，`mvn -q -pl common -Dtest=CrossThreadDispatchContractTest test` 绿。
- [x] 1.3 子阶段 1 验收：`mvn -q -pl scene-server -Dtest=BattleServiceEnterBattleMissingTest,BattleMessageParserTest test` 与 `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 2. 子阶段 2：簇 B battle 内调用面（S1）

落地目录为 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/`（battle 作用域，owner=每 battle 的 `BattleActorRuntime` 虚拟线程）；各文件保持单一顶层类型、A10 合规、≤2000 / 200 有效行。

- [x] 2.1 改 `battle/combat/BattleCombatAppService.java`、`battle/move/BattleMovementMessageService.java`、`battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java` 等 14 处 `battleService.getUserBattle(userId)` 调用面：改为由 `@BattleScope` 图注入的本场 `BattleInfo` 只读视图 / `BattleCapabilityBundle` 能力域窄接口取值（沿用 `BattlePlayerStateMessageService:1996` 的 `capabilityBundle.getBattleInfo()` 先例），SHALL NOT 再经进程级注册表反查；新增 / 修改的字段与构造参数 SHALL 满足 J9（不持有 `BattleSession` 根对象）与 J10（跨契约族目标发布后只读）；验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_layer_hygiene.py --all`、`python scripts/ci/check_cross_scope_dependency.py --self-test` 与 `mvn -q -pl common -Dtest=CrossScopeDependencyContractTest test` 通过，SHALL NOT 向 `cross_scope_dependency_allowlist.txt` 追加条目或抬高计数。
- [x] 2.2 补 S1 语义锁 `scene-server/src/test/java/.../process/BattleContextLookupEliminationContractTest.java` 的 `#s1_battleCodeShallNotLookUpProcessRegistry`（簇 B 范围：`battle/*` 4 个文件零 `battleService.getUserBattle`；簇 C 完成后由 3.3 扩展为覆盖 `process/BattleService.java` 与 `util/BattleMessageParser.java` 的完整断言）；验证真红：把 `BattleCombatAppService.java:115` 改回 `battleService.getUserBattle(userId)` 后该测试 SHALL FAIL，字节级恢复后 GREEN，记录两次输出。
- [x] 2.3 子阶段 2 验收：`mvn -q -pl scene-server -Dtest=BattleServiceSelectRunePhaseTest,BattleServiceFinishRulesTest,BattleStateDurationTest,BattleContextLookupEliminationContractTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 3. 子阶段 3：簇 C 进程级 service 与解析链（S1 / S2）

落地目录为 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/` 与 `.../util/`。

- [ ] 3.1 改 `process/BattleService.java`（单一顶层类型 `BattleService`、`ProcessService`，A10 合规、≤2000 / 200 有效行）：18 处读点按 D1 簇 C 收口，已接收 `BattleInfo battle` 的 6 个方法 SHALL 由调用方补传战斗内上下文 / 能力域窄接口，SHALL NOT 再按 `battleId` 反查 `BattleSession`；确需跨作用域的读 SHALL 由 owner 线程具名命令或进程级窄接口完成，且 SHALL NOT 在本文件 / 新文件新增 `offerCommand` / `submitCommand` / `executeInBattle` 调用点（线程来源：投递点必须仍落在 `cross_thread_dispatch_allowlist.txt` 已登记文件内）；验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_cross_thread_dispatch.py` 与 `python scripts/ci/check_all.py` 第 13 步通过。
- [ ] 3.2 改 `util/BattleMessageParser.java`、`util/UserBattleIdResolver.java` 与 `process/BattleEntryAppService.java` 重连快照处：解析链的 battleId SHALL 由批 A 的 `RouteInboundBattleMessageCommand` 在 owner 线程经进程级窄接口提供，`BattleMessageParser` SHALL NOT 持有 `EnhancedBattleSessionManager` 字段；若实证 `UserBattleIdResolver` 无生产调用点则按簇 A 死代码口径删除，SHALL NOT 留空壳；验证：`mvn -q -pl scene-server -Dtest=BattleMessageParserTest,BattleServiceEnterBattleMissingTest test` 与第 13 步门禁绿。
- [ ] 3.3 补 S2 语义锁 `#s2_dispatchGateJudgementShallStayIntact` 与 S3 `#s3_deadLookupCodeShallBeRemovedWithItsBaseline`：断言 `check_cross_thread_dispatch.py` 判据字符串、`allowlist=8`、死方法与基线条目均不存在；验证真红（三处，各记录 FAIL / GREEN 两次输出）：往 `cross_thread_dispatch_allowlist.txt` 追加一条新条目、把 `check_cross_thread_dispatch.py` 的 `UNDECLARED_DISPATCH` 判据改空、恢复 `BattleEntryAppService.handlePlayerDisconnect` 死方法；三处 SHALL 分别令 `CrossThreadDispatchContractTest` 或对应语义锁方法 FAIL，字节级恢复后 GREEN；并把 S1 语义锁扩展为覆盖 `process/BattleService.java` 与 `util/BattleMessageParser.java` 的完整断言。
- [ ] 3.4 子阶段 3 验收：`mvn -q -pl scene-server -Dtest=BattleContextLookupEliminationContractTest,BattleMessageParserTest,CreateBattleThreadStartOrderTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 4. 集成回归（仅集成检查）

- [ ] 4.1 全量回归：`mvn -q -pl scene-server test` 与 `mvn -q test`（8 模块）在同一 commit 上跑；勾选时记录证据：完整命令、退出码、用例数与该 commit hash；`python scripts/ci/check_all.py` 全 14 步同树通过；`openspec validate eliminate-scene-registry-lookups --strict` 通过。
- [ ] 4.2 复核「不静默扩范围」：`git status --short` 与 `git diff --name-only origin/main` 确认未触碰 `BattleSessionRegistry` 三字段、`thread_ownership_allowlist.txt` 85 条、`UserNetRegistry` / `GateServerManager` 与任何门禁脚本判据；`python scripts/ci/check_hotswap_structural_diff.py` 报告 P1/P6 结构变更并确认按停服更新发布；归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

## Workflow follow-up

- 批 B 验收完成后按项目节奏归档本 change，并由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`、批 E `GateServerManager`、批 F+ 其它模块基线；「基线到期 / 批次判据」门禁增强另开 change。
