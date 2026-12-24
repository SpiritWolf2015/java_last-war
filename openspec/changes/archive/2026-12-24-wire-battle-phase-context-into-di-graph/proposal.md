# Proposal

## Why

批 A（`2026-12-24-confine-battle-session-registry-to-global-actor`）、批 B 簇 A+B（`2026-12-24-eliminate-scene-registry-lookups`）、簇 C 的 C1（`2026-12-24-eliminate-battle-service-registry-reads`）已依次归档，但 `BattleSessionRegistry` 三张表仍是 `ConcurrentHashMap`、`thread_ownership_allowlist.txt` 仍是 85 条。归档产物一致把 C2/C3 钉在装配时序上：`BattleSessionRuntimeFactory:91-99` 在 `BattleSeed` 阶段就 `new BattleHeartbeatTickSystem(battleService, battleInfo)` 并包成 `BattlePhaseHeartbeatDelegate` 交给 `BattleSeed`；而 `BattleSession` 要到 `factory.create(battleSeed)` → `BattleComponent.battleSession()` 之后才存在，`BattleGraphInitializer.applyRuntimeParameters(session)`（`:389-390`）才把 delegate 设到根对象。因此 `BattleService.advanceBattlePhase` 这条 phase 链拿不到本场 `BattleSession` / `BattleCapabilityBundle`，16 处直接反查进程级注册表（`getBattleInfo` 3 / `getUserBattleInfo` 2 / `getBattleSession` 10 / `getActiveBattleCount` 1）与 `BattleEntryAppService:109` 重连快照读点一直无法收口。本 change 在 apply 阶段实证后收敛为**子阶段 1 交付批次**：只交付装配时序对齐，C2 / C3 另开 change。

## What Changes

- **装配时序对齐**：`BattleHeartbeatTickSystem` SHALL 由 `@BattleScope` 编译期图经 `@Inject` 构造器构造并注入本场上下文（`BattleInfo` / `BattleCapabilityBundle` / `BattleRuntimeState` 或新增的进程级窄接口），SHALL NOT 再由 `BattleSessionRuntimeFactory` 在 `BattleSeed` 阶段 `new`；`BattlePhaseHeartbeatDelegate` SHALL 在 `BattleGraphInitializer.initialize(session)` / `applyRuntimeParameters(session)` 已有本场 `BattleSession` 的时序构造（沿用 `:335-336` 既有 `new ActorTickDelegate` / `new SessionHeartbeatDelegate` 先例），`BattleSeed` SHALL 只保留纯数据入参、SHALL NOT 携带依赖本场根对象的委托。
- **C2 / C3 另开 change**：apply 阶段实证 `BattleService` 有 20+ 处 `session.*` 用法，其中 `BattleSession.startBattle()`（`:481-490`）不是单行 facade（含 `lifecycleCoordinator.startBattle()` 与 `runtimeState` / `reconnectSnapshotService` / `sightRegistrationService` 四处编排），`BattlePhaseContextAccess` 窄接口要实现它就得把根对象生命周期逻辑搬进承载者；`BattleLifecycleAccess` / `BattleCommandAccess` 现有方法集也无等价入口。C2 的 16 处反查与 C3 重连快照读点 SHALL 在重新设计后再收口，本 change SHALL NOT 静默扩范围。
- **不做**：不动 `getUserNetInfo` 2 处（属 `UserNetRegistry`，归批 D）、不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`、不改 `BattleEntryAppService` 的契约作用域错位（存量，另开批次）。
- **不改门禁判据**：`check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` / `check_cross_scope_dependency.py` / `check_di_contract_coverage.py` 判据、`check_all.py` 步骤数、既有 spec Requirement SHALL 逐字不变；`cross_thread_dispatch_allowlist.txt` 仍 8 条、`thread_ownership_allowlist.txt` 仍 85 条；`cross_scope_dependency_allowlist.txt` 的 `BattleService|6|0|` 计数 SHALL 只减不增（若实测增加 SHALL 先调整依赖形态而非抬计数）；SHALL NOT 新增投递调用点文件。
- **BREAKING**：无外部 API / 协议变化；`BattleSeed` 构造签名、`BattleService` 方法签名与图装配形态变化，协议线格式、消息 ID 与战斗数值逐字不变。

## Capabilities

### New Capabilities

- `battle-phase-context-wiring`：定义战斗阶段推进 SHALL 由 `@BattleScope` 图构造的组件在正确装配时序驱动、心跳委托 SHALL 在本场根对象已存在时接线，以及门禁判据与基线只减不增形态 SHALL 保持的可判定行为契约（S1/S2）。

### Modified Capabilities

无。`process-global-actor`、`battle-state-datasource`、`battle-object-graph-composition`、`battle-single-track-di`、`cross-thread-dispatch-only`、`battle-context-lookup-elimination`、`battle-service-context-ownership` 的 Requirement 已描述目标行为，本 change 对齐实现、不修改其 Requirement。

## Impact

- 代码：`scene-server` 的 `process/BattlePhaseTickSink.java`（新增）、`battle/system/BattleHeartbeatTickSystem.java`、`battle/di/ProcessSingletonModule.java`、`battle/di/BattleSeed.java`、`battle/di/BattleGraphInitializer.java`、`battle/manager/BattleSessionRuntimeFactory.java`、`process/BattleService.java`（仅补 `implements`）、`battle/system/BattleHeartbeatTickSystemTest.java` 与新增 `BattlePhaseContextWiringContractTest` 语义锁。`BattleComponent` / `BattlePhaseHeartbeatDelegate` / `BattleService` 方法体未改动。
- 门禁与基线：`check_all.py` 14 步全绿；两份基线 8 / 85 条不变；`cross_scope_dependency_allowlist.txt` 只经只减不增下调；`check_di_contract_coverage.py` 的 `no-new-of-in-battle-layer` 判据按「被构造类型契约族」判定，新组件 SHALL 声明恰好一个层次契约且由图构造。
- 结构变更与发布：`@Inject` 构造器、`implements`、字段与方法签名变更属 `JVM热更友好编码规范` 的 P1/P6，SHALL 走停服更新，SHALL NOT 走热更 patch。
- 架构原则与项目约束：触及 **A1**（线程边界与职责边界）、**A2**（业务单例由编译期 DI 图持有，无 Spring 注解 / `getInstance()`）、**A6**（完整复刻 C++ 语义，不照抄死代码）、**A10**（一文件一主体、J1~J10、`@BattleScope` 单轨 DI、源文件规模）。不触及 A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 装配时序与上下文注入收口，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
