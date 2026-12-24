# Proposal

## Why

批 A（`2026-12-24-confine-battle-session-registry-to-global-actor`）、批 B 簇 A+B（`2026-12-24-eliminate-scene-registry-lookups`）、簇 C 的 C1（`2026-12-24-eliminate-battle-service-registry-reads`）、装配时序子阶段 1（`2026-12-24-wire-battle-phase-context-into-di-graph`）与战斗启动生命周期下沉（`2026-12-24-relocate-battle-start-lifecycle`）已依次归档，心跳委托已在 `BattleGraphInitializer.initialize(session)` 接线、启动编排已由 `@BattleScope` 的 `BattleLifecycleCoordinator` 独占。但 `BattleService` 仍有 10 处 `enhancedBattleSessionManager.getBattleSession(battleId)` 直接反查进程级注册表、`BattleEntryAppService:109` 仍有 1 处重连快照读点；`BattleSessionRegistry` 三字段仍是 `ConcurrentHashMap`、`thread_ownership_allowlist.txt` 仍 85 条。C1 design 的 D2 与 `relocate-battle-start-lifecycle` design D1 一致把 C2/C3 的前置障碍钉在「心跳入口装配时序」与「启动能力无法由图内组件表达」，两者现已解除。本 change 让本场战斗阶段能力经图内承载者以窄接口暴露、由进程级编排只经方法参数接收，收口全部反查与重连读点，为批 C 的容器降级销项清除最后一个调用面前置条件。

## What Changes

- **本场上下文承载者入图**：新增 `BattlePhaseContextAccess` 窄接口与 `@BattleScope` / `InBattleService` 承载者，注入 `BattleLifecycleCoordinator` / `BattleCapabilityBundle` / `BattleFinishRulesService` / `BattleMapNpcManager` / `BattleReconnectSnapshotService` / `BattleLifecycleAccessImpl` 等图内既有承载者，暴露启动、结束规则判定与重置、结束出口绑定、地图 NPC 加载、视野断线通知、OB 广播、单位与能力包查询等具名能力；SHALL NOT 持有 `BattleSession` 根对象字段（J9），SHALL NOT 由 `new` 或手写装配器构造（`battle-single-track-di`）。
- **`BattleService` 只经方法参数接收本场上下文**：`advanceBattlePhase` 及 phase 链、`finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` / `handlePlayerDisconnection` / `trySelectHero` 等方法新增 `BattlePhaseContextAccess` 参数；10 处 `getBattleSession` 与随之而来的 `session.*` 取数改为经该参数的能力入口；`BattleService` SHALL NOT 持有任何 per-battle 字段，方法内业务逻辑、参数校验与日志键逐字保留。
- **心跳链与入口调用面适配**：`BattlePhaseTickSink.advanceBattlePhase` 增加本场上下文参数，`BattleHeartbeatTickSystem` 注入承载者并传入；`BattlePhaseAppService` / `BattlePlayerStateMessageService` / `DisconnectPlayerCommand` 等 battle 内调用方经图内注入的承载者传参；`BattleCommand.execute(BattleSession session)` 已有 session 的命令对象按既有形态适配。
- **C3 重连读点收口**：`BattleEntryMessageService` 注入 `BattleCommandAccess`，`BattleEntryAppService.enterBattle` 经方法参数接收本场重连能力，`:109` 的 `getBattleSession` + `getCapabilityBundle().sendReconnectHeroPrivateSnapshots` 改为窄接口单行委托；`BattleEntryAppService` 的契约作用域错位存量不动，另开批次。
- **本 change 不做**：不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`、不改任何门禁判据与 `cross_scope_dependency_allowlist.txt` 计数、不新增投递点（`cross_thread_dispatch_allowlist.txt` 8 条不变）、不改协议线格式 / 消息 ID / 战斗数值 / C++ 对齐结论。

## Capabilities

### New Capabilities

- `battle-phase-context-access`：定义本场战斗阶段能力 SHALL 由 `@BattleScope` 承载者以窄接口暴露并经方法参数传给进程级编排、进程级编排 SHALL NOT 反查进程级会话注册表、以及门禁与基线只减不增形态 SHALL 保持的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `process-global-actor` / `battle-state-datasource` / `battle-context-lookup-elimination` / `cross-thread-dispatch-only` / `battle-phase-context-wiring` / `battle-start-lifecycle-ownership` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`scene-server` 的 `battle/world/BattlePhaseContextAccess.java` 与 `BattlePhaseContextAccessImpl.java`（新增）、`process/BattlePhaseTickSink.java`、`battle/system/BattleHeartbeatTickSystem.java`、`process/BattleService.java`、`process/BattleEntryAppService.java`、`battle/entry/BattleEntryMessageService.java`、`battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java`、`battle/entry/DisconnectPlayerCommand.java`、`battle/di/BattleGraphInitializer.java`（仅装配接线）及对应定向测试与新增语义锁。`BattleSession` 职责边界、`BattleSessionRegistry` 三字段、`EnhancedBattleSessionManager` 容器形态与 `BattleComponent` 出口未改动。
- 门禁：第 3 步线程归属（85 条）、第 4 步 DI 覆盖率（281 → 282 点，新增承载者构造点 +1）、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递（8 条）、第 14 步跨作用域依赖（`BattleService|6|0|`、`refs=155`）判据与计数均不变；新增承载者由图构造点纳入 DI 覆盖，SHALL 声明恰好一个层次契约。
- **BREAKING**：无外部 API / 协议变化；`BattlePhaseTickSink` / `BattleService` / `BattleEntryAppService` 方法签名与承载者构造签名变化属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级编排不持有 per-battle 字段、根对象职责边界不下沉）、**A2**（承载者由 `@BattleScope` 编译期图构造并构造器注入）、**A6**（C++ 对齐逻辑逐字保留，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、`@BattleScope` 单轨 DI、源文件规模）。不触及 A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 上下文注入与调用面收口，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
