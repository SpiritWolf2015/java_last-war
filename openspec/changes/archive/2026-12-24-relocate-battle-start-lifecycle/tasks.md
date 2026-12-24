# Tasks

本 change 是「战斗会话注册表分批销项」路线图的**战斗启动生命周期下沉批次**：把 `BattleSession.startBattle()` 四处编排迁入 `BattleLifecycleCoordinator`，根对象退化为单行 facade，为 C2/C3 的上下文注入与批 C 容器降级销项清除结构性前置条件。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`、`cross_thread_dispatch_allowlist.txt` 8 条与 `cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|` 不变。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。每条验收记录命令、退出码、定向用例数与 commit hash。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 编排归协调器、根对象单行委托 | 1.1 / 1.2 / 1.3 / 2.1 | `BattleStartLifecycleOwnershipContractTest#s1_startOrchestrationShallLiveInCoordinator` |
| S2 时序与幂等等价 | 1.2 / 1.3 / 2.2 | `BattleStateIntegrationTest` / `BattleSessionReconnectWorldSnapshotsTest` / `BattleLifecycleCoordinatorTest` + `BattleStartLifecycleOwnershipContractTest#s2_startOrderAndIdempotenceShallStayEquivalent` |
| S3 门禁与基线保持 | 2.1 / 3.1 | `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`（既有）+ `BattleStartLifecycleOwnershipContractTest#s3_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核

- [x] 0.1 实证 `BattleSession.java:481-490` 含 `enteringInProgress` 守卫、`lifecycleCoordinator.startBattle()`、`runtimeState.setBattleState(BattleState.IN_PROGRESS)`、`reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis())`、`sightRegistrationService.addAllPlayersToSight()` 四处编排；`:223,225,320,322` 为两个承载者字段与装配器赋值。
- [x] 0.2 实证 `BattleLifecycleCoordinator` 为 `@BattleScope` / `InBattleService`，`startBattle()` 已含人数门槛与 `SessionLifecycleState.IN_PROGRESS` 置位，`bindDependencies` 已注入 `runtimeState` / `state` 等；`BattleGraphInitializer:167,169,181` 已注入两个承载者与协调器，二者 `@Inject` 构造器不反向依赖协调器，DAG 无环。
- [x] 0.3 实证启动调用面：`BattleService.enterInProgress`（`:880` / `:902`）、`BattleLifecycleCoordinatorTest` 3 处、`BattleSessionReconnectWorldSnapshotsTest` 2 处、`BattleStateIntegrationTest` / `HeroWantUseSkillChaseTest` 各 1 处；`EnhancedBattleSessionManager.startBattle(long)` 调 `session.start()`（owner 线程启动，与 `startBattle()` 不同入口）。
- [x] 0.4 复核 `battle-session-facade-slimming` / `battle-object-graph-composition` / `battle-state-progression` / `battle-single-track-di` / `battle-phase-context-wiring` / `cross-thread-dispatch-only` spec 已描述目标行为，本 change 不修改其 Requirement。
- [x] 0.5 实测基线：投递 8 条、线程归属 85 条、J10 `BattleService|6|0|`、DI 覆盖 281 点；`check_all.py` 14 步当前全绿。

## 1. 子阶段 1：编排下沉与编译期图注入（S1）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/`，不新增生产类。

- [x] 1.1 改 `BattleLifecycleCoordinator.java`：`@Inject` 构造器新增 `BattleReconnectSnapshotService` / `BattleSightRegistrationService` 两个 `final` 字段（同族 `InBattleService`，SHALL NOT 扩 `bindDependencies`、SHALL NOT 持有 `BattleSession`）；验证 `python scripts/ci/check_di_contract_coverage.py`（281 点零违规）、`python scripts/ci/check_cross_scope_dependency.py`（`refs=155` 零违规、J10 计数未抬高）、`python scripts/ci/check_layer_hygiene.py --all`（J9 纯全量硬门禁）通过。
- [x] 1.2 把 `BattleSession.startBattle()` 的四处编排与幂等守卫整体迁入 `BattleLifecycleCoordinator.startBattle()`，动作顺序与 `System.currentTimeMillis()` 口径、LOGGER 模板、中文注释（含 `CSSBattle::SetBattleState(eSSBS_Playing)` 引用）逐字等价；`BattleSession.startBattle()` 只保留一行委托；验证 `mvn -q -pl scene-server -DskipTests compile` exit=0、`python scripts/ci/check_hotswap_shape.py --all` 与 `python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.3 适配 `BattleLifecycleCoordinatorTest` 的 3 处 `new BattleLifecycleCoordinator(...)` 夹具（补两个承载者 mock / 真实实例）；跑 `mvn -q -pl scene-server -Dtest=BattleLifecycleCoordinatorTest,BattleStateIntegrationTest,BattleSessionReconnectWorldSnapshotsTest,HeroWantUseSkillChaseTest,CreateBattleThreadStartOrderTest,BattleServiceEnterBattleMissingTest test` exit=0 并记录用例数；`BattleService.enterInProgress` 两处调用面 SHALL 零改动。
- [x] 1.4 子阶段 1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；`git diff` 复核未触碰 `BattleGraphInitializer` / `BattleComponent` / `BattleSeed` / `BattleService` / `BattleEntryAppService`；本地 commit（未 push）并记录 hash。

## 2. 语义锁与真红验证（S1 / S2 / S3）

- [x] 2.1 新增 `scene-server/src/test/java/.../sceneserver/battle/manager/BattleStartLifecycleOwnershipContractTest.java`（一文件一主体、A10 合规、沿用 `BattlePhaseContextWiringContractTest` 的 `readRepo` / `repoFileExists` 兼容 surefire cwd 形态）：`#s1_startOrchestrationShallLiveInCoordinator` 断言根对象 `startBattle()` 方法体无 `runtimeState.setBattleState` / `initializeRushTiming` / `addAllPlayersToSight`、协调器 `startBattle()` 含五类动作与两个承载者字段；`#s2_startOrderAndIdempotenceShallStayEquivalent` 断言协调器内动作先后与 `enteringInProgress` 守卫；`#s3_gatesAndBaselinesShallStayIntact` 断言第 13 步判据字符串、投递基线 8 条、线程归属基线 85 条、`BattleService|6|0|`。
- [x] 2.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一编排动作改回 `BattleSession.startBattle()` → `S1_TRUE_RED exit=1`；调换协调器内两处动作先后或删 `enteringInProgress` 守卫 → `S2_TRUE_RED exit=1`；往投递基线追加条目或改空判据 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [x] 2.3 补证：`openspec validate relocate-battle-start-lifecycle --strict` exit=0；`git status --short` 确认未触碰 `BattleSessionRegistry` 三字段、三份基线文件与任何门禁脚本判据。

## 3. 最终回归与归档准备

- [x] 3.1 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 85 条、第 4 步 281 点、第 5 步 `--all`、第 11 步 J1~J9、第 12 步规模、第 13 步 8 条、第 14 步 `refs=155`）；全部定向测试 exit=0；记录用例数与本地 commit hash。
- [x] 3.2 归档准备：按 `openspec-sync-specs` 把 `battle-start-lifecycle-ownership` 同步到主 spec，`openspec validate --specs` 通过；归档说明注明「纯 Java 生命周期编排归位，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）；change 目录移至 `openspec/changes/archive/<date>-relocate-battle-start-lifecycle/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 归档后由用户手动 push（`.codebuddy/rules/Git操作边界规则.md`：AI 只做本地 commit）。
- C2/C3（另开 change）：按 D1 结论让 `BattlePhaseContextAccess` 承载者注入 `BattleLifecycleCoordinator` 并以窄接口暴露启动能力，收口 `BattleService` 16 处直接反查、`BattleEntryAppService:109` 重连快照读点及调用面与测试桩。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`（含 `getUserNetInfo` 2 处）、批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位另开批次；「基线到期 / 批次判据」门禁增强另开 change。
- 本次构造器签名变更属 P1 结构变更，发布走停服更新，SHALL NOT 作为 hotfix patch。
