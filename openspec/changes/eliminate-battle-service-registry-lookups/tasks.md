# Tasks

本 change 是「战斗会话注册表分批销项」路线图簇 C 的 **C2/C3 交付批次**：新建 `@BattleScope` 本场上下文承载者，收口 `BattleService` 10 处 `getBattleSession` 与 `BattleEntryAppService:109` 重连快照读点，为批 C 容器降级销项清除调用面前置条件。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`、`cross_thread_dispatch_allowlist.txt` 8 条与 `cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|` / `refs=155` 不变。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。每条验收记录命令、退出码、定向用例数与 commit hash。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 反查点退场且本场能力可达 | 1.1 / 1.2 / 2.1 / 2.2 | `BattlePhaseContextAccessOwnershipContractTest#s1_registryLookupsShallBeGone` |
| S2 调用面收口等价 | 2.2 / 3.1 | `BattleServiceFinishRulesTest` / `BattleServiceSelectRunePhaseTest` / `BattleHeartbeatTickSystemTest` / `BattleServiceEnterBattleMissingTest` + `BattlePhaseContextAccessOwnershipContractTest#s2_phaseBehaviorShallStayEquivalent` |
| S3 门禁与基线保持 | 2.3 / 3.2 | `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`（既有）+ `BattlePhaseContextAccessOwnershipContractTest#s3_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核

- [x] 0.1 实证 `BattleService` 10 处 `getBattleSession`（`:232,287,564,607,641,681,781,878,900,931`）、23 处 `enhancedBattleSessionManager.` 调用；`bootstrapBattleWorldIfNeeded`（`:913-1152`）含约 20 处 `session.*` 能力调用；`BattleEntryAppService:109` 1 处重连快照读点。
- [x] 0.2 实证 `BattleHeartbeatTickSystem`（`@BattleScope`，注入 `BattlePhaseTickSink` / `BattleSeed`）、`BattleGraphInitializer.initialize(session)` 心跳委托接线、`BattleLifecycleCoordinator.startBattle()` 已独占启动编排、`BattleCommandAccess` 已含 `sendReconnectHeroPrivateSnapshots`；6 个拟注入承载者均在同一 `@BattleScope` 图且不反向依赖新承载者，DAG 无环。
- [x] 0.3 实证调用面：`BattlePhaseAppService` / `BattlePlayerStateMessageService` / `BattleCombatAppService` / `BattleEntryMessageService`（`@BattleScope`）、`DisconnectPlayerCommand`（`execute(BattleSession)`）、`BattleServiceFinishSink`；`advanceBattlePhase` 直接测试调用 4 处 + `BattleHeartbeatTickSystemTest` verify 1 处；相关测试类 37 个。
- [x] 0.4 复核 `process-global-actor` / `battle-state-datasource` / `battle-context-lookup-elimination` / `cross-thread-dispatch-only` / `battle-phase-context-wiring` / `battle-start-lifecycle-ownership` spec 已描述目标行为，本 change 不修改其 Requirement。
- [x] 0.5 实测基线：投递 8 条、线程归属 85 条、J10 `BattleService|6|0|` 与 `refs=155`、DI 覆盖 281 点（新增承载者构造点后 282 点）；`check_all.py` 14 步当前全绿。

## 1. 子阶段 1：承载者入图与心跳链接线（S1）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/`，新增 2 个生产类。

- [ ] 1.1 新增 `BattlePhaseContextAccess.java` 窄接口与 `BattlePhaseContextAccessImpl.java`（`@BattleScope` / `InBattleService`，`@Inject` 构造器注入 `BattleLifecycleCoordinator` / `BattleCapabilityBundle` / `BattleFinishRulesService` / `BattleMapNpcManager` / `BattleReconnectSnapshotService` / `BattleLifecycleAccessImpl`），暴露 design D1 的具名能力；验证 `python scripts/ci/check_di_contract_coverage.py`（282 点、新增构造点零违规）、`check_cross_scope_dependency.py`（`refs=155` 零违规）、`check_layer_hygiene.py --all`（J9 纯全量）、`check_hotswap_shape.py --all`、`check_java_size.py --all` 通过。
- [ ] 1.2 改 `BattlePhaseTickSink.advanceBattlePhase` 加本场上下文参数、`BattleHeartbeatTickSystem` 注入承载者并传入；`mvn -q -pl scene-server -DskipTests compile` exit=0（Dagger 图无环）；适配 `BattleHeartbeatTickSystemTest` 的 verify。
- [ ] 1.3 子阶段 1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；`git diff` 复核未触碰三份基线与门禁脚本；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：`BattleService` 10 处反查与调用面收口（S1 / S2）

- [ ] 2.1 `BattleService` 的 `advanceBattlePhase` 与 phase 链、`finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` / `handlePlayerDisconnection` / `trySelectHero` 新增 `BattlePhaseContextAccess` 参数；10 处 `getBattleSession` 与 `session.*` 取数改为承载者具名入口，业务逻辑、参数校验、日志键与空值兜底逐字保留；`BattleService` SHALL 零 `getBattleSession`、SHALL NOT 持有 per-battle 字段。
- [ ] 2.2 适配调用面与测试桩：`BattlePhaseAppService` / `BattlePlayerStateMessageService` / `BattleCombatAppService` / `DisconnectPlayerCommand` / `BattleServiceFinishSink` 经图内注入的承载者传参；`BattleServiceFinishRulesTest` / `BattleServiceSelectRunePhaseTest` / `BattleHeartbeatTickSystemTest` 与其余相关定向测试适配；跑启动 / 阶段 / 结束 / 入场相关定向测试 exit=0 并记录用例数。
- [ ] 2.3 子阶段 2 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：C3 重连读点、语义锁与归档（S1 / S2 / S3）

- [ ] 3.1 `BattleEntryMessageService` 注入 `BattleCommandAccess`，`BattleEntryAppService.enterBattle` 新增同类型参数，`:109-112` 改为窄接口单行委托并去掉 `BattleSession` import 与 `getBattleSession`；适配 `BattleServiceEnterBattleMissingTest` 等入场定向测试。
- [ ] 3.2 新增 `scene-server/src/test/java/.../sceneserver/battle/world/BattlePhaseContextAccessOwnershipContractTest.java`（一文件一主体、A10 合规、沿用 `readRepo` 兼容 surefire cwd 形态）：`#s1_registryLookupsShallBeGone` 断言两处进程级编排零 `getBattleSession`、承载者由图构造且恰好一个契约、窄接口覆盖迁出能力；`#s2_phaseBehaviorShallStayEquivalent` 断言心跳链传参与启动能力方法、重连读点形态；`#s3_gatesAndBaselinesShallStayIntact` 断言第 13 步判据字符串、投递基线 8 条、线程归属基线 85 条、`BattleService|6|0|`。
- [ ] 3.3 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；恢复任一 `getBattleSession` → `S1_TRUE_RED exit=1`；删承载者启动能力方法或改空心跳链传参 → `S2_TRUE_RED exit=1`；往投递基线追加条目或改空判据 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 3.4 补证：`openspec validate eliminate-battle-service-registry-lookups --strict` exit=0；`git status --short` 确认未触碰 `BattleSessionRegistry` 三字段、三份基线文件与任何门禁脚本判据。
- [ ] 3.5 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 85 条、第 4 步 282 点、第 5 步 `--all`、第 11 步 J1~J9、第 12 步规模、第 13 步 8 条、第 14 步 `refs=155`）；全部定向测试 exit=0；按 `openspec-sync-specs` 把 `battle-phase-context-access` 同步到主 spec，`openspec validate --specs` 通过；归档说明注明「纯 Java 上下文注入与调用面收口，无 C++ 语义变更，不同步对应服务器知识库」；change 目录移至 `openspec/changes/archive/<date>-eliminate-battle-service-registry-lookups/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 归档后由用户手动 push（`.codebuddy/rules/Git操作边界规则.md`：AI 只做本地 commit）。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`（含 `getUserNetInfo` 2 处）、批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位另开批次；「基线到期 / 批次判据」门禁增强另开 change。
- 本次方法签名与构造器签名变更属 P1 结构变更，发布走停服更新，SHALL NOT 作为 hotfix patch。
