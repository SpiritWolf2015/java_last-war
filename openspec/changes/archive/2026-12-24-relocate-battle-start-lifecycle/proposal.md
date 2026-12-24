# Proposal

## Why

批 A（`2026-12-24-confine-battle-session-registry-to-global-actor`）、批 B 簇 A+B（`2026-12-24-eliminate-scene-registry-lookups`）、簇 C 的 C1（`2026-12-24-eliminate-battle-service-registry-reads`）与装配时序子阶段 1（`2026-12-24-wire-battle-phase-context-into-di-graph`）已依次归档，但 `BattleSessionRegistry` 三张表仍是 `ConcurrentHashMap`、`thread_ownership_allowlist.txt` 仍是 85 条。归档产物一致把 C2/C3 的剩余障碍钉在 `BattleSession.startBattle()`（`BattleSession.java:481-490`）：它不是单行 facade，而是含 `lifecycleCoordinator.startBattle()`、`runtimeState.setBattleState(BattleState.IN_PROGRESS)`、`reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis())`、`sightRegistrationService.addAllPlayersToSight()` 四处编排的生命周期逻辑；`BattlePhaseContextAccess` 窄接口要实现它就得把根对象逻辑搬进承载者，而 `BattleLifecycleAccess` / `BattleCommandAccess` 现有方法集也无等价入口。因此 `BattleService` 的 16 处直接反查与 `BattleEntryAppService:109` 重连快照读点一直无法收口。本 change 先把这段编排下沉到图内既有的 `BattleLifecycleCoordinator`，让根对象退化为单行 facade、让「战斗启动」成为 `@BattleScope` 图内组件可表达的能力，为 C2/C3 与批 C 的容器降级销项清除最后一个结构性前置条件。

## What Changes

- **战斗启动编排下沉**：`BattleLifecycleCoordinator`（`@BattleScope`、`InBattleService`）的 `startBattle()` SHALL 承接原 `BattleSession.startBattle()` 的四处编排与幂等守卫，语义、时序与 C++ 对齐结论（`CSSBattle::SetBattleState(eSSBS_Playing)`）逐字不变；`BattleSession.startBattle()` SHALL 退化为单行 facade 委托，SHALL NOT 保留业务分支或状态写入。
- **承载者依赖经编译期图注入**：`BattleLifecycleCoordinator` 的 `@Inject` 构造器 SHALL 新增 `BattleReconnectSnapshotService` / `BattleSightRegistrationService` 两个 `@BattleScope` `InBattleService` 承载者（`BattleGraphInitializer:167,169` 已注入二者，二者均不反向依赖协调器，编译期图保持 DAG）；SHALL NOT 经 `BattleSession` 根对象 accessor 取依赖，SHALL NOT 扩 `bindDependencies` 参数做手工装配。
- **C2/C3 另开 change**：`BattleService` 16 处直接反查、`BattleEntryAppService:109` 重连快照读点及 `BattlePhaseContextAccess` 承载者，SHALL 在本 change 完成后由后续 change 收口；本 change SHALL NOT 静默扩范围。
- **本 change 不做**：不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`、不改任何门禁判据与 `cross_scope_dependency_allowlist.txt` 计数、不新增投递点（`cross_thread_dispatch_allowlist.txt` 8 条不变）。

## Capabilities

### New Capabilities

- `battle-start-lifecycle-ownership`：定义战斗启动编排 SHALL 由图内生命周期协调器独占、根对象 SHALL 只做单行 facade 委托、C++ 对齐的启动时序与幂等语义 SHALL 保持等价，以及门禁与基线只减不增形态 SHALL 保持的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `battle-session-facade-slimming` / `battle-object-graph-composition` / `battle-state-progression` / `battle-single-track-di` / `battle-phase-context-wiring` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`scene-server` 的 `battle/manager/BattleLifecycleCoordinator.java`、`battle/manager/BattleSession.java`、`battle/manager/BattleLifecycleCoordinatorTest.java`、`battle/manager/BattleStateIntegrationTest.java`、`battle/manager/BattleSessionReconnectWorldSnapshotsTest.java` 等启动相关定向测试；新增语义锁测试。`BattleGraphInitializer` / `BattleComponent` / `BattleSeed` / `BattleService` / `BattleEntryAppService` 未改动。
- 门禁：第 3 步线程归属（85 条）、第 4 步 DI 覆盖率（281 点）、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递（8 条）、第 14 步跨作用域依赖（`BattleService|6|0|`）判据与计数均不变。
- 无外部依赖、配置、数据库、协议或线格式变更；无 C++ 语义变更，不同步对应服务器知识库（`.codebuddy/rules/移植文档沉淀规则.md` §4）。
