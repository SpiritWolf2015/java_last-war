# Design

## Context

见 `proposal.md` 的 Why。实测上下文（2026-12-24，全库 grep）：

- `BattleService`（`sceneserver/process/`，1460 行、`ProcessService` + `BattlePhaseTickSink`，由 `SceneServiceConfiguration` 显式装配、非 Dagger 图构造）持有 `EnhancedBattleSessionManager` 字段，共 23 处 `enhancedBattleSessionManager.` 调用，其中 **10 处 `getBattleSession`**：`:232` `handlePlayerDisconnection`、`:287` `trySelectHero`、`:564` `handleInProgressPhase`、`:607` / `:641` `finishBattle`、`:681` `broadcastBattleResult`、`:781` `buildFinishBattleReport`、`:878` / `:900` `enterInProgress`、`:931` `bootstrapBattleWorldIfNeeded`。`:913-1152` 的 `bootstrapBattleWorldIfNeeded` 用同一个局部 `session` 变量承接约 20 处 `getCapabilityBundle().xxx` / `getMapNpcManager()` / `getReconnectSnapshotService()` / `getRandomSeed()` / `notifyCurCp` 等能力调用。
- 10 处中 8 处所在方法已带 `BattleInfo battle` 参数；`handlePlayerDisconnection(Long userId)` / `trySelectHero(Long userId, int heroId)` 只有 userId。心跳链 `advanceBattlePhase(BattleInfo, long)`（`:407`）分派到 `handleSelectHeroPhase` / `handleSelectRunePhase` / `handleLoadingPhase` / `handleInProgressPhase`，后者再调 `enterInProgress` / `bootstrapBattleWorldIfNeeded` / `finishBattle`。
- `BattleHeartbeatTickSystem`（`@BattleScope` `InBattleService`）注入 `BattlePhaseTickSink` 与 `BattleSeed`，`tick(nowMillis)` 单行委托 `sink.advanceBattlePhase(seed.getBattleInfo(), nowMillis)`；`BattleGraphInitializer.initialize(session)` 已在 session 存在时接 `BattlePhaseHeartbeatDelegate`，上一批 `wire-battle-phase-context-into-di-graph` 已解决 C1 记的「心跳入口早于 BattleSession 创建」障碍。
- `BattleLifecycleCoordinator`（`@BattleScope` `InBattleService`）已独占 `startBattle()` 并注入 `BattleReconnectSnapshotService` / `BattleSightRegistrationService`；`BattleCommandAccess` 已含 `sendReconnectHeroPrivateSnapshots`、`sendReconnectWorldSnapshots` 等 28 个命令入口，其实现 `BattleCommandAccessImpl` 由 `BattleGraphInitializer.initialize` 的 `bindDependencies` 注入 `bundle` / `sightSystem` / `reconnectSnapshotService` / `mapNpcManager` 等。
- `BattleCapabilityBundle`（`battle/world/`，实现 `BattleCombatAccess` 等多个窄接口、无 `InBattle*` 契约标记）、`BattleFinishRulesService` / `BattleMapNpcManager` / `BattleReconnectSnapshotService` / `BattleLifecycleAccessImpl`（均 `InBattleService`）已在同一 `@BattleScope` 图中，彼此不依赖新建承载者，DAG 无环。
- `BattleEntryAppService`（`ProcessService`、131 行）`:109` 在 `isReconnect` 分支反查 `getBattleSession(battleId)` 后 `session.getCapabilityBundle().sendReconnectHeroPrivateSnapshots(userId)`；其调用方 `BattleEntryMessageService`（`@BattleScope` `InBattleService`）只注入 `BattleEntryAppService`，可注入 `BattleCommandAccess` 后把本场重连能力作为方法参数传入。
- 调用面实测：`BattlePhaseAppService` / `BattlePlayerStateMessageService` / `BattleCombatAppService`（`@BattleScope` `InBattleService`，已注入 `BattleCommandAccess` / `BattleCapabilityBundle` / `runtimeState`）、`DisconnectPlayerCommand`（`BattleCommand`，`execute(BattleSession session)` 已有 session）、`BattleServiceFinishSink`、`AiHeroSelectTickSystem` 等；涉及 `BattleService` 的测试类 37 个，`advanceBattlePhase` 直接调用点 4 处 + `BattleHeartbeatTickSystemTest` 1 处 verify。
- 门禁现状：`cross_thread_dispatch_allowlist.txt` 8 条、`thread_ownership_allowlist.txt` 85 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|`（`refs=155`）、DI 覆盖 281 点（新增承载者 `@Inject` 构造点与 `@Provides` 绑定后为 283 点）；`check_all.py` 14 步全绿。

## Goals / Non-Goals

**Goals:**

- 让本场战斗阶段能力成为 `@BattleScope` 图内承载者经窄接口可表达、经方法参数可达的能力，消除 `BattleService` 10 处与 `BattleEntryAppService:109` 的注册表反查。
- `BattleService` 仍为 `ProcessService` 进程级单例、仍由显式装配入口构造，SHALL NOT 持有 per-battle 字段；业务逻辑逐字保留，只替换取数来源。
- 门禁判据与基线（投递 8 条 / 线程归属 85 条 / J10 `BattleService|6|0|` / `refs=155` / DI 283 点：281 + 新增图内构造点 2）零变化。
- 新增语义锁把「恢复反查」「删承载者能力」「追加基线 / 改空判据」三类回退变成真红。

**Non-Goals:**

- 不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目、不动 `UserNetRegistry` / `GateServerManager`（批 C/D/E 另开 change）。
- 不改 `BattleEntryAppService` 契约作用域错位存量，不改 `BattleSession` 职责边界与四层契约体系。
- 不改 `check_all.py` 任何一步判据、不动三份基线文件、不新增跨线程投递点、不改协议线格式 / 消息 ID / 战斗数值 / C++ 对齐结论。
- 不移动既有类包路径，不改 `BattleComponent` 出口与 `BattleSeed` 携带内容。

## Decisions

### D1 新建承载者 + 方法参数传递，不传根对象、不投递命令（主线）

新增 `BattlePhaseContextAccess` 窄接口与 `BattlePhaseContextAccessImpl`（`@BattleScope` `InBattleService`，落 `battle/world/`），经 `@Inject` 构造器注入 `BattleLifecycleCoordinator` / `BattleCapabilityBundle` / `BattleFinishRulesService` / `BattleMapNpcManager` / `BattleReconnectSnapshotService` / `BattleLifecycleAccessImpl` 等同族承载者，暴露具名能力：`startBattle()`（协调器）、`notifyPlayerDisconnected(long)`、`sendMsgToOB(Message,int)`、`checkAllOfflineTimeout(BattleInfo,long)`、`resetFinishRules()`、`bindBattleFinishSink(BattleFinishSink)`、`loadMapConfigNpc()`、`getRandomSeed()`、`resolveLoserBaseObjGuid(int)`、`resolveHeroObjGuid(BattleUserInfo)`、`getUnit(long)`、`capabilityBundle()`、`reconnectSnapshotService()` 等。`BattleService` 的方法链新增 `BattlePhaseContextAccess context` 参数，10 处反查与随之而来的 `session.*` 取数改为经该参数的入口；`BattlePhaseTickSink.advanceBattlePhase` 同步加参，由 `BattleHeartbeatTickSystem` 注入承载者后传入。

理由：① 承载者由图构造并注入同族依赖，符合 `battle-single-track-di` 单轨目标态与 J9，且启动能力可直接委托已下沉的 `BattleLifecycleCoordinator`（`relocate-battle-start-lifecycle` design D1 的结论）；② 方法参数传递不新增投递点、不引入请求-响应同步原语、不抬高 J10 跨族字段计数（脚本只判字段与构造参数）；③ 与 C1 design D2「只替换取数来源、方法内逻辑逐字保留」一致。

**否决的备选**：

1. **把 `BattleSession` 根对象作为方法参数传给 `BattleService`**：改动最小，但与 `cross-thread-dispatch-only` 的「SHALL NOT 提供以本场战斗根对象为参数的转发壳」擦边，且 `relocate-battle-start-lifecycle` design D1 已明确不做此权衡。
2. **把 `bootstrapBattleWorldIfNeeded` 整段下沉到 battle 内 service**：240 行逻辑含 `heroTypeAssigner` / `unitConfig` / `gateServerManager` 等进程级依赖，会引入大量跨族字段与 J10 计数抬高，远超本批。
3. **全部读点改成投递全局命令并等待结果**：`ProcessGlobalCommand` fire-and-forget，同步返回查表结果需 Future 请求-响应，与 `cross-thread-dispatch-only` 的「SHALL NOT 提供内联执行能力」相悖（C1 design D1 已否决）。
4. **把 `BattleService` 整体改为 `@BattleScope` per-battle 实例**：1460 行、`ProcessService` 且显式装配，牵动 `ProcessSingletonModule` / `BattleGraphInitializer` 与单轨目标态（C1 design D1 已否决）。

### D2 C3 复用既有 `BattleCommandAccess`，不新增宽接口

`BattleEntryMessageService` 注入 `BattleCommandAccess`（其实现已在图内且 `bindDependencies` 已接线），`BattleEntryAppService.enterBattle` 新增同类型参数，`:109-112` 改为 `commandAccess.sendReconnectHeroPrivateSnapshots(userId)`，去掉 `BattleSession` import 与 `enhancedBattleSessionManager.getBattleSession`；`session != null` 的既有空值兜底由图内承载者始终可达保证，行为等价。

### D3 承载者落点与命名

两个新生产文件落 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/`：与既有 `BattleCommandAccess` / `BattleLifecycleAccessImpl` 同包，`scope_of()` 判 battle，与 `InBattleService` 契约一致；承载者恰好声明一个 `InBattleService`，无 `static final` 业务常量（J1）、无 `transient`（J4）、不持有 `BattleSession` 根对象字段（J9 纯全量硬门禁）、不新增业务 `*Utils`（J8）。新增测试语义锁 `scene-server/src/test/java/.../sceneserver/battle/world/BattlePhaseContextAccessOwnershipContractTest.java` 沿用 `BattleStartLifecycleOwnershipContractTest` 的 `readRepo` 兼容 surefire cwd 形态，一文件一主体、无嵌套 / 匿名 / lambda / 方法引用 / switch（A10）。

### D4 门禁、基线与跨族依赖

不新增投递点（第 13 步 8 条不变）；承载者注入目标均为同族 `InBattleService` 或无契约标记的 `BattleCapabilityBundle`，不产生新的跨契约族字段，J10 `refs=155` 与 `BattleService|6|0|` 不变；`check_di_contract_coverage.py` 按被构造类型判定，新增承载者由 `@Inject` 构造器纳入覆盖且 SHALL 恰好实现一个作用域契约；`check_layer_hygiene.py` 的 J2/J3（后缀与契约一致）、`check_hotswap_shape.py` 的 H1/H2/H3 均按既有形态保持。方法签名与构造器签名变更属 P1 结构变更，**本次发布 SHALL 走停服更新，不得作为 hotfix patch**。

### D5 分批路线图

批次：批 A / 批 B 簇 A+B / 簇 C C1 / 装配时序子阶段 1 / 启动生命周期下沉（均已归档）→ **本 change（C2/C3 调用面收口）** → 批 C `BattleSessionRegistry` 降级 + 销 1 条 `thread_ownership_allowlist.txt`（85 → 84）→ 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块。每批独立验证、独立本地 commit（不 push）、各批另开 change；本 change 内部按 3 个子阶段推进：① 承载者入图与心跳链接线；② `BattleService` 10 处反查与调用面收口；③ C3 重连读点、语义锁、真红验证与归档。

### D6 回滚

任一子阶段失败即回滚该子阶段本地 commit（不 push），保留前序成果；各子阶段独立 commit 便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Risks / Trade-offs

- **`BattleService` 方法签名改动牵动十余调用点与 37 个相关测试类**：按子阶段分组改造，每组跑对应定向测试 + `check_all.py` 并单独本地 commit；改动前逐方法 grep 生产调用点。
- **承载者注入面较宽**：`bootstrapBattleWorldIfNeeded` 的 20 余处能力调用使 `BattlePhaseContextAccess` 方法集偏多；仅暴露既有能力域聚合的 getter 与少量具名动作，SHALL NOT 把 `BattleSession` 根对象或进程级管理器放进接口。
- **`session == null` 兜底语义**：图内承载者始终可达，但 SHALL 保留原有空值判断形态（改为 context 非空判断或承载者内部空值兜底），避免 `bootstrapBattleWorldIfNeeded` 的 NPE 面变化。
- **DI 循环风险**：以上 6 个被注入承载者当前均不依赖新承载者；后续若让它们反向注入会触发 `[Dagger/DependencyCycle]`，由编译期图直接报错。
- **收敛节奏**：本 change 只交付调用面收口，不直接销任何基线条目；`thread_ownership_allowlist.txt` 仍 85 条，销项仍依赖批 C。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 SRP | 满足 | 本场能力归图内承载者；`BattleService` 只做进程级编排且方法内逻辑逐字保留 |
| 2 OCP | 满足 | 通过新增窄接口与承载者扩展，未改框架契约、未加分支开关 |
| 3 LSP | 不适用 | 无继承 / 子类替换 |
| 4 DIP | 满足 | 进程级编排依赖窄接口而非进程级会话管理器实现；承载者依赖图注入的同族承载者 |
| 5 ISP | 满足 | 复用 `BattleCommandAccess` 既有命令入口；新接口按实际迁出能力具名声明，不新增跨战斗全局反查入口 |
| 6 LoD | 满足 | 消除 `BattleService` → `EnhancedBattleSessionManager` → registry → `BattleSession` 长链穿透 |
| 7 CARP | 满足 | 用方法参数组合与构造器注入，不靠继承 |
| 8 A1 | 满足 | `BattleService` SHALL NOT 持有 per-battle 字段；`BattleSession` 职责边界不动 |
| 9 A2 | 满足 | 承载者由 `@BattleScope` 编译期图经 `@Inject` 构造并注入；无 `new` 四类契约实例、无 Spring 容器注解 / `getInstance()` |
| 10 A3 | 不适用 | 不新增虚拟线程 / 调度器 |
| 11 A4 | 不适用 | 不涉服务发现 / 配置缺失兜底 |
| 12 A5 | 不适用 | 不涉连接路由 |
| 13 A6 | 满足 | 只替换取数来源，C++ 对齐逻辑逐字保留；不照抄死代码、不引入 Java 自造规则 |
| 14 A7 | 不适用 | 不涉 ID 生成与下发 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 满足 | 只写 `java_last-war`，未触碰 `cpp_lastwar` / `unity_lastwar` |
| 17 A10 | 满足 | 2 个新生产文件 + 1 个语义锁，各一顶层类型，无嵌套 / 匿名 / lambda / 方法引用 / switch |
| 18 A10 / P1-P6 | 注意 | 方法签名与构造器签名变更属 P1 结构变更，本次发布 SHALL 走停服更新，不作为 hotfix patch |
| 19 A10 / 4.1.2 | 满足 | 承载者恰好一个 `InBattleService`；无新增 `static final` 常量 / `transient` / 业务 `*Utils`；不持有 `BattleSession` 根对象字段（J9 纯全量硬门禁）；状态写仍经既有具名入口（J7） |
| 20 A10 / 规模规范 | 满足 | `BattleService` 1460 行低于 2000，改动 SHALL NOT 抬高有效行数；不追加 `java_size_allowlist.txt` |
| 21 A10 / 4.1.3 | 满足 | 注入目标为同契约族 `InBattleService`，不产生新的跨族字段，J10 计数与三份基线零变化；不加锁、不换并发容器、不新增基线条目 |
