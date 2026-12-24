# Design

## Context

见 `proposal.md` 的 Why。`BattleSession.startBattle()`（`BattleSession.java:481-490`）当前是四处编排：先用 `runtimeState.getBattleState() != BattleState.IN_PROGRESS` 取 `enteringInProgress`，再 `lifecycleCoordinator.startBattle()`（内含人数门槛与 `SessionLifecycleState.IN_PROGRESS` 置位），随后在 `enteringInProgress && lifecycleCoordinator.getBattleState() == SessionLifecycleState.IN_PROGRESS` 守卫下写 `runtimeState.setBattleState(BattleState.IN_PROGRESS)`、`reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis())`、`sightRegistrationService.addAllPlayersToSight()`。

`BattleLifecycleCoordinator` 已是 `@BattleScope` / `InBattleService`，`@Inject` 构造器持有 `actorRuntime` / `playerMembershipService` / `unitRegistry` / `datasource` / `state`，并经 `bindDependencies(...)` 后置拿到 `tickDispatcher` / `specializedLifecycle` / `runtimeState` / `identityAccess` / `threadContext`；`startBattle()` 已有且已实现人数门槛与会话状态置位。`BattleGraphInitializer:167,169,181` 已注入 `BattleReconnectSnapshotService`（`@BattleScope` / `InBattleService`，`initializeRushTiming`）、`BattleSightRegistrationService`（`@BattleScope` / `InBattleService`，`addAllPlayersToSight`）与 `BattleLifecycleCoordinator`；两个承载者的 `@Inject` 构造器只依赖 `BattleSeed` / `BattleOutboundGateway` / `BattlePlayerRuntimeService` / `BattleUnitLookup` / `SightSystem`，**均不反向依赖协调器**，因此把二者加入协调器 `@Inject` 构造器不会形成 `[Dagger/DependencyCycle]`。

启动入口调用面：`BattleService.enterInProgress`（`:880`、`:902` 两处 `session.startBattle()`）经 `enhancedBattleSessionManager.getBattleSession(...)` 反查进程级注册表；`BattleStateIntegrationTest` / `BattleSessionReconnectWorldSnapshotsTest` / `HeroWantUseSkillChaseTest` / `BattleLifecycleCoordinatorTest` 直接调 `startBattle()`。这些调用面本 change 不动，只保证行为等价。

## Goals / Non-Goals

**Goals:**

- 让「战斗启动」成为 `@BattleScope` 编译期图内 `InBattleService` 可表达的能力，消除 C2/C3 的结构性前置障碍。
- `BattleSession.startBattle()` 退化为单行 facade 委托，符合 `.codebuddy/rules/BattleSession拆分开发规则.md` §2 白名单与 §3 红线。
- 四处编排的动作顺序、幂等守卫、状态值、时间戳与 C++ 对齐结论逐字等价。
- 门禁判据与基线（投递 8 条 / 线程归属 85 条 / J10 `BattleService|6|0|` / DI 281 点）零变化。

**Non-Goals:**

- 不收口 `BattleService` 16 处直接反查、`BattleEntryAppService:109` 重连快照读点，不落 `BattlePhaseContextAccess` 承载者（C2/C3 另开 change）。
- 不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目、不动 `UserNetRegistry` / `GateServerManager`。
- 不改 `check_all.py` 任何一步判据、不动三份基线文件、不新增跨线程投递点。
- 不改 `BattleComponent` / `BattleGraphInitializer` / `BattleSeed` / `BattleService` / `BattleEntryAppService`，不移动既有类的包路径。

## Decisions

### D1 编排下沉到既有协调器，两个承载者经 `@Inject` 构造器注入（主线）

把四处编排与幂等守卫整体搬入 `BattleLifecycleCoordinator.startBattle()`；`BattleSession.startBattle()` 只留一行 `lifecycleCoordinator.startBattle()`。协调器 `@Inject` 构造器新增 `BattleReconnectSnapshotService` / `BattleSightRegistrationService` 两个参数并赋给 `final` 字段，`runtimeState` / `state` 沿用已有字段，不新增根对象字段、不扩 `bindDependencies` 参数。

理由：① 协调器已是「battle 生命周期总编排器」（类级 Javadoc），由它承接启动编排符合 SRP，且 `startBattle()` 已存在；② 两承载者已由同一 `@BattleScope` 图构造且无环，构造器注入符合 `battle-single-track-di` 单轨目标态与 J9；③ 后续 C2 的 `BattlePhaseContextAccess` 承载者可注入协调器（同契约族）并以窄接口方法暴露启动能力，无需再把根对象逻辑搬进承载者。

**否决的备选**：

1. **扩 `bindDependencies` 参数把两承载者传进协调器**：`BattleGraphInitializer` 已持有二者、改动看似更小，但属于手写后置装配，与 `battle-single-track-di` 的「`@Inject` 构造器注入、SHALL NOT 经手写装配器构造」冲突，且把编排依赖藏进 bind 时序。
2. **新建 `BattleStartOrchestrator`（`battle/system/*Service`）**：能力域更单一，但会新增一个 `@BattleScope` 承载者、改图组件出口与装配点、扩大 DI 覆盖与测试面，而协调器已天然是该能力的归属者，属过度设计。
3. **直接把 `BattleSession` 作为方法参数传给 `BattleService`，绕过窄接口**：虽不撞 J9（只禁字段持有），但与 `cross-thread-dispatch-only` 的「SHALL NOT 提供以本场战斗根对象为参数的转发壳」擦边，且需重新论证跨族依赖口径；本 change 不解决 C2，不做此权衡。

### D2 时序与幂等语义保持

协调器内动作顺序固定为：人数门槛判定（不足则 WARN 返回，SHALL NOT 写业务状态）→ `state.setBattleState(IN_PROGRESS)` → 幂等守卫 `enteringInProgress && state.getBattleState() == SessionLifecycleState.IN_PROGRESS` → `runtimeState.setBattleState(BattleState.IN_PROGRESS)` → `reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis())` → `sightRegistrationService.addAllPlayersToSight()`。`enteringInProgress` 由 `runtimeState.getBattleState() != BattleState.IN_PROGRESS` 在方法入口取得，与根对象原实现一致；`System.currentTimeMillis()` 口径、既有 LOGGER 模板与两处中文注释（含 `CSSBattle::SetBattleState` 引用）随代码迁到协调器，SHALL NOT 改写语义。

### D3 新文件落点与论证

本 change **不新增生产类**：只扩 `battle/manager/BattleLifecycleCoordinator.java`（既有 `@BattleScope` `InBattleService` 编排器，落在 `battle/manager/` 与 `BattleSession` 同包，属既有生命周期协调器归位，不移动包路径以免扩大范围）与改 `battle/manager/BattleSession.java`（根对象 facade）。新增文件只有测试侧语义锁 `scene-server/src/test/java/.../sceneserver/battle/manager/BattleStartLifecycleOwnershipContractTest.java`，落在被测协调器 / 根对象同包，沿用 `BattlePhaseContextWiringContractTest` / `BattleServiceContextOwnershipContractTest` 的「读仓库源码 + 兼容 surefire cwd」形态。按 `BattleSession拆分开发规则.md` §4.1 目录规则，本 change 不涉及新增运行态 / 模型 / tick system / service / dao，故无需新落点。

### D4 门禁、基线与跨族依赖

不新增投递点（第 13 步 8 条不变）；协调器注入的是同族 `InBattleService` 承载者，不产生新的跨契约族字段，J10 `refs` 计数与 `BattleService|6|0|` 不变；`check_di_contract_coverage.py` 按被构造类型判定，两承载者均已声明 `InBattleService` 且已由同一图构造，DI 覆盖点仍 281；`check_layer_hygiene.py` 的 J9（不持有根对象）、J1~J4（协调器无新增 `static final` 常量、无 `transient`）、`check_hotswap_shape.py` 的 H1/H2/H3 均按既有形态保持。构造器新增两个参数属 P1 结构变更，**本次发布 SHALL 走停服更新，不得作为 hotfix patch**（见 Impact）。

### D5 分批路线图

批次：批 A / 批 B 簇 A+B / 簇 C C1 / 装配时序子阶段 1（均已归档）→ **本 change（战斗启动生命周期下沉）** → C2/C3（`BattleService` 16 处反查 + `BattleEntryAppService:109`，可按 D1 结论让 `BattlePhaseContextAccess` 注入协调器）→ 批 C `BattleSessionRegistry` 降级 + 销 1 条 `thread_ownership_allowlist.txt`（85 → 84）→ 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块。每批独立验证、独立本地 commit（不 push）、各批另开 change；本 change 内部按 3 个子阶段推进。

### D6 回滚

任一子阶段失败即回滚该子阶段本地 commit（不 push），保留前序成果；各子阶段独立 commit 便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Risks / Trade-offs

- **协调器构造器变更会牵连 `BattleLifecycleCoordinatorTest` 的 3 处 `new BattleLifecycleCoordinator(...)`**：需在测试夹具补两个 mock / 真实承载者，属可预期的定向适配。
- **Dagger 循环风险**：两承载者当前不依赖协调器，但后续若在 `BattleReconnectSnapshotService` / `BattleSightRegistrationService` 注入协调器会形成环；编译期图会直接报 `[Dagger/DependencyCycle]`，本 change 的语义锁不覆盖后续改动，需在 C2/C3 复核。
- **`runtimeState` 仍是 bind 注入**：`startBattle()` 在 `initialize(session)` 完成后才会被 phase 链调用，时序上 `runtimeState` 已绑定；若未来把启动提前到 bind 之前会 NPE，属既有装配时序约束，本 change 不改。
- **收敛节奏**：本 change 只交付结构性前置条件，不直接销任何基线条目；`thread_ownership_allowlist.txt` 仍 85 条，销项仍依赖后续 C2/C3 与批 C。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 SRP | 满足 | 启动编排归入既有的「battle 生命周期总编排器」；根对象只做单行委托，两承载者仍各管 rush timing / 视野注册 |
| 2 OCP | 满足 | 通过扩协调器 `startBattle()` 方法体与构造器依赖实现，未改对外 API、未加分支开关 |
| 3 LSP | 不适用 | 无继承 / 子类替换 |
| 4 DIP | 满足 | 协调器依赖两个 `@BattleScope` `InBattleService` 承载者（图构造的具体实现经构造器注入），未依赖根对象或进程级容器 |
| 5 ISP | 满足 | 复用既有承载者的具名方法 `initializeRushTiming` / `addAllPlayersToSight`，未新增宽接口 |
| 6 LoD | 满足 | 根对象不再经自身字段取三个承载者；协调器只调直接注入的承载者方法，不链式穿透 |
| 7 CARP | 满足 | 用组合（构造器注入）而非继承 |
| 8 A1 | 满足 | `BattleSession.startBattle()` 只保留单行委托，零业务分支与状态写入（`BattleSession拆分开发规则.md` §2/§3） |
| 9 A2 | 满足 | 承载者由 `@BattleScope` 编译期图构造并注入；无 `new` 四类契约实例、无手写装配器、无 `getInstance()` / `@Autowired` / `@Bean` / `@Value` / `@Component` 与 Spring Boot 启动壳；配置只读一次 XML |
| 10 A3 | 不适用 | 不新增虚拟线程；owner 线程为既有 `BattleActorRuntime` |
| 11 A4 | 不适用 | 不涉服务发现 / 配置缺失兜底 |
| 12 A5 | 不适用 | 不涉连接路由 |
| 13 A6 | 满足 | 无 C++ 语义变更，四处编排与 `CSSBattle::SetBattleState(eSSBS_Playing)` 注释逐字迁移；未照抄死代码 |
| 14 A7 | 不适用 | 不涉 ID 生成与下发 |
| 15 A8 | 不适用 | 不涉线格式 / msgpack |
| 16 A9 | 满足 | 只写 `java_last-war`，未触碰 `cpp_lastwar` / `unity_lastwar` |
| 17 A10 | 满足 | 不新增生产文件；测试语义锁一文件一主体，无嵌套 / 匿名 / lambda / 方法引用 / switch |
| 18 A10 | 注意 | 协调器 `@Inject` 构造器新增 2 参数属 P1 结构变更，本次发布 SHALL 走停服更新，不作为 hotfix patch；`check_hotswap_structural_diff.py` 默认报告态 |
| 19 A10 / 4.1.2 | 满足 | 协调器仍恰好一个 `InBattleService`；无新增 `static final` 常量 / `transient` / 业务 `*Utils`；不持有 `BattleSession` 根对象字段（J9 纯全量硬门禁），状态写入沿用既有 `runtimeState.setBattleState` / `state.setBattleState`，不新增实体 setter 调用面（J7） |
| 20 A10 / 规模规范 | 满足 | 协调器与根对象改动未抬高有效行数，远低于 2000 / 200 阈值；不追加 `java_size_allowlist.txt` |
| 21 A10 / 4.1.3 | 满足 | 注入目标为同契约族 `InBattleService`，不产生新的跨族字段，J10 计数与三份基线零变化；不加锁、不换并发容器、不新增基线条目 |
