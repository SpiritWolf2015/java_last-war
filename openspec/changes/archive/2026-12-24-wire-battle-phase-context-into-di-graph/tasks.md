# Tasks

本 change 是「战斗会话注册表分批销项」路线图的**装配时序对齐子阶段 1 交付批次**：把心跳阶段推进系统纳入 `@BattleScope` 编译期图、委托在 `BattleGraphInitializer.initialize(session)` 已有本场根对象时接线。apply 阶段实证后用户裁定收敛归档，C2 / C3（`BattleService` 16 处反查与 `BattleEntryAppService` 重连快照读点）另开 change。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 心跳委托装配时序 | 1.1 / 1.2 / 1.3 / 2.1 | `BattlePhaseContextWiringContractTest#s1_heartbeatDelegateShallBeWiredAfterSessionExists` |
| S2 门禁与基线保持 | 2.2 / 3.1 | `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`（既有）+ `BattlePhaseContextWiringContractTest#s2_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核

- [x] 0.1 实证 `BattleSessionRuntimeFactory:91-99` 在 `BattleSeed` 阶段 `new BattleHeartbeatTickSystem(battleService, battleInfo)` 并包成 `BattlePhaseHeartbeatDelegate`；`BattleSession` 要到 `factory.create(battleSeed)` → `BattleComponent.battleSession()` 后才存在，`BattleGraphInitializer:389-390` 才把 delegate 设到根对象。
- [x] 0.2 实证 `BattleGraphInitializer` 为 `@BattleScope` / `@Inject` 构造且 `initialize(BattleSession session)` 以参数接收根对象，`:335-336` 已有具名 delegate 构造先例；`check_cross_scope_dependency.py` 按 `implements` 契约族判定跨族引用、`check_di_contract_coverage.py` 要求图构造对象声明作用域契约，故新组件 SHALL 只依赖无层次契约窄接口。
- [x] 0.3 实证 `BattleService` 16 处直接反查与 `BattleEntryAppService:109` 重连快照读点；`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|` 只减不增。
- [x] 0.4 复核 `process-global-actor` / `battle-state-datasource` / `battle-object-graph-composition` / `battle-single-track-di` / `cross-thread-dispatch-only` spec 已描述目标行为，本 change 不修改其 Requirement。
- [x] 0.5 C2 实证：`BattleService` 有 20+ 处 `session.*` 用法，`BattleSession.startBattle()`（`:481-490`）含 `lifecycleCoordinator` / `runtimeState` / `reconnectSnapshotService` / `sightRegistrationService` 四处编排，不是单行 facade；窄接口路线需先重新设计，用户裁定收敛为子阶段 1 归档、C2/C3 另开 change。

## 1. 子阶段 1：图装配时序（S1）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/`、`.../battle/system/`、`.../battle/di/`、`.../battle/manager/`。

- [x] 1.1 新增 `process/BattlePhaseTickSink.java`（窄接口、无层次契约，`void advanceBattlePhase(BattleInfo, long)`，由 `BattleService implements`；恰好一个顶层类型、A10 合规）；`battle/di/ProcessSingletonModule.java` 加 `@Provides @Singleton` 转发同一 `BattleService` 实例；验证 `check_hotswap_shape.py --all`、`check_java_size.py --all`、`check_layer_hygiene.py --all` 通过。
- [x] 1.2 改 `battle/system/BattleHeartbeatTickSystem.java`（`@BattleScope` + `@Inject` 构造，`implements InBattleService`，注入 `BattlePhaseTickSink` / `BattleSeed`，SHALL NOT 直接持有 `BattleService`）；改 `battle/di/BattleSeed.java` 删除 `heartbeatTickDelegate` 字段与 12 参构造器最后一参（保留 6 参测试构造）；改 `battle/manager/BattleSessionRuntimeFactory.java` 删除 delegate / 心跳系统构造与 seed 传参；验证 `check_di_contract_coverage.py`（281 点零违规）、`check_cross_scope_dependency.py --self-test` 与 `CrossScopeDependencyContractTest` 通过，J10 计数未抬高。
- [x] 1.3 改 `battle/di/BattleGraphInitializer.java`（`@Inject` 构造器加 `BattleHeartbeatTickSystem`，`applyRuntimeParameters(session)` 在 session 已存在时 `new BattlePhaseHeartbeatDelegate(heartbeatTickSystem)` 并 `session.setHeartbeatTickDelegate(...)`）；`BattleComponent` / `BattlePhaseHeartbeatDelegate` 形态不变；验证 `mvn -q -pl scene-server -DskipTests compile` exit=0、`BattleHeartbeatTickSystemTest` / `CreateBattleThreadStartOrderTest` / `BattleActorRuntimeTest` exit=0、`check_cross_thread_dispatch.py` 与 `check_all.py` 第 13 步通过（投递点未新增）。
- [x] 1.4 补 S1 语义锁 `BattlePhaseContextWiringContractTest#s1_heartbeatDelegateShallBeWiredAfterSessionExists`：断言 factory 零 `new BattleHeartbeatTickSystem`、`BattleSeed` 零 `heartbeatTickDelegate`、图初始化器设置具名委托、心跳系统含 `@BattleScope` / `@Inject` / `BattlePhaseTickSink`；验证 `mvn -q -pl scene-server -Dtest=BattlePhaseContextWiringContractTest test` exit=0。
- [x] 1.5 子阶段 1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 4 步 DI 覆盖率 281 点、第 13 步 allowlist=8 violations=0、第 14 步 refs=155 violations=0）；本地 commit `c5abe6dc`（未 push）。

## 2. 语义锁与最终验证

- [x] 2.1 补齐 `BattlePhaseContextWiringContractTest#s2_gatesAndBaselinesShallStayIntact`（断言 `check_cross_thread_dispatch.py` 判据字符串、投递基线 8 条、线程归属基线 85 条、`BattleService|6|0|`）。
- [x] 2.2 真红验证：`BASELINE_GREEN exit=0`；把委托构造改回 `BattleSessionRuntimeFactory` 阶段或让 `BattleSeed` 重新持有委托 → `S1_TRUE_RED exit=1`；往投递基线追加条目 / 改空判据 → `S2_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。
- [x] 2.3 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0、`openspec validate wire-battle-phase-context-into-di-graph --strict` exit=0；`git status --short` 确认未触碰 `BattleSessionRegistry` 三字段、`thread_ownership_allowlist.txt` 85 条与任何门禁脚本判据。

## Workflow follow-up

- 归档后由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- C2/C3（另开 change）：先按 `BattleSession.startBattle()` 生命周期编排重新设计上下文形态（下沉到 `BattleLifecycleCoordinator` 或论证直接传根对象参数），再收口 `BattleService` 16 处反查、`BattleEntryAppService:109` 重连快照读点及调用面与测试桩。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`（含 `getUserNetInfo` 2 处）、批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位另开批次；「基线到期 / 批次判据」门禁增强另开 change。
- 归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
