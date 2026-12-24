# Design

## Context

现状与动机见 proposal.md - Why。补充本设计所需的实测上下文：

- `BattleSessionRuntimeFactory.createRuntime`（`:91-99`）在 `BattleSeed` 阶段构造 `LongConsumer heartbeatTickDelegate = new BattlePhaseHeartbeatDelegate(new BattleHeartbeatTickSystem(currentSeed.getBattleService(), battleInfo))`，随后 `factory.create(battleSeed)` 才产出 `BattleComponent`，再由 `battleComponent.battleSession()` 得到 `BattleSession`。`BattleGraphInitializer.applyRuntimeParameters(BattleSession session)`（`:389-390`）把 seed 里的 delegate 设到根对象，`BattleSession:1023` 在 owner 线程按 100ms 调用 `heartbeatTickDelegate.accept(nowMillis)`。
- `BattleHeartbeatTickSystem`（`battle/system/`，无契约声明）只有 `BattleService` + `BattleInfo` 两个字段，`tick()` 单行委托 `battleService.advanceBattlePhase(battleInfo, nowMillis)`；它是 phase 链入口，`BattleService` 的 16 处反查中 6 个 `private` 方法（`handleInProgressPhase` / `finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded`）都在这条内部链上，用到 `session.getFinishRules()` / `session.getCapabilityBundle()` / `session.startBattle()` / `session.setBattleFinishSink()` / `session.getMapNpcManager()`。
- `BattleCapabilityBundle`（`battle/world/`，`implements` 多个能力域窄接口、无 `InBattle*` 层次契约）已提供 `getBattleInfo()` / `getFinishRules()` / `getMapNpcManager()`；`startBattle()` / `setBattleFinishSink()` 仍在 `BattleSession` 上。`BattleGraphInitializer` 是 `@BattleScope`、`@Inject` 构造、`initialize(BattleSession session)` 执行后置 bind，`:335-336` 已有 `new ActorTickDelegate(...)` / `new SessionHeartbeatDelegate(session)` 的具名委托构造先例；类注释明确「本类 SHALL NOT 注入 `BattleSession`」（字段注入会形成编译期环），但 `initialize(session)` 以参数接收是合规的。
- `BattleGraphInitializer` 的 `@Inject` 构造器已注入 `BattleCapabilityBundle bundle`、`BattleTickDispatcher tickDispatcher`、`BattleActorRuntime actorRuntime` 等图内组件；`ProcessSingletonSeed` 含 `BattleService`，经 `ProcessSingletonModule` 的 `@Provides` 向 `@BattleScope` 图提供进程级 service（如 `BattlePhaseAppService` 已注入 `BattleService`）。
- 门禁现状：`cross_thread_dispatch_allowlist.txt` 8 条、`thread_ownership_allowlist.txt` 85 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|`；`check_di_contract_coverage.py` 要求图构造业务对象恰好声明一套作用域契约，`no-new-of-in-battle-layer` 按被构造类型契约族判定；`check_cross_scope_dependency.py` 按 `implements` 契约族（含继承链）判定字段 / 构造参数的跨族引用；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` 锁定判据与真实仓库零违规。
- 批 A 的 `CreateBattleSink` / `InboundMessageRouteSink` 与簇 B 的能力域窄接口是既有先例：`ProcessPojo` 层命令只依赖无层次契约的窄接口，避免四层单向依赖与跨族引用违规。

## Goals / Non-Goals

**Goals:**

- 把心跳阶段推进系统的构造从「早于 `BattleSession` 的 factory / `BattleSeed` 阶段」移到「`@BattleScope` 图构造、`BattleGraphInitializer.initialize(session)` 接线」，使本场上下文在正确时序可用。
- 让 `BattleService` 的 16 处直接反查与 `BattleEntryAppService:109` 重连快照读点改为由调用方 / phase 链传入本场上下文，删除 `EnhancedBattleSessionManager` 依赖。
- 保持四套门禁判据、`check_all.py` 步骤数、两份基线（8 / 85 条）不变；`cross_scope_dependency_allowlist.txt` 只经只减不增下调。
- 用语义锁把「委托构造回退到 Seed 阶段」「恢复直接反查」「追加基线 / 改空判据」三类回退变成真红。

**Non-Goals:**

- 不动 `getUserNetInfo` 2 处（属 `UserNetRegistry`，归批 D）、不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）。
- 不改 `BattleService` 的 `ProcessService` 契约声明与进程级单例装配形态；不改 `BattleEntryAppService` 的契约作用域错位（存量，另开批次）；不改 `BattleSession` 职责边界与四层契约体系。
- 不改任何 `scripts/ci/*.py` 判据、`check_all.py` 步骤数或既有 spec 的 Requirement；不改协议线格式、消息 ID、战斗数值、C++ 对齐结论；不引入新线程、调度器或请求-响应同步原语。

## Decisions

### D1 主线：心跳系统纳入 `@BattleScope` 图，委托在图初始化阶段接线

| 步骤 | 落地 |
|---|---|
| 1 | `BattleHeartbeatTickSystem` 加 `@BattleScope` + `@Inject` 构造，声明 `InBattleService`，注入 `BattlePhaseTickSink`（无契约窄接口）、`BattleInfo`（seed）、`BattlePhaseContextAccess`（能力域窄接口）；`tick()` 改为 `sink.advanceBattlePhase(battleInfo, nowMillis, context)` |
| 2 | `BattleSeed` 删除 `heartbeatTickDelegate` 字段与 12 参构造器最后一参（保留 6 参测试构造）；`BattleSessionRuntimeFactory` 删除 `new BattleHeartbeatTickSystem` / `new BattlePhaseHeartbeatDelegate` 与 seed 传参 |
| 3 | `BattleGraphInitializer` 的 `@Inject` 构造器加 `BattleHeartbeatTickSystem`；`applyRuntimeParameters(session)` 在 `session` 已存在时 `session.setHeartbeatTickDelegate(new BattlePhaseHeartbeatDelegate(heartbeatTickSystem))`（沿用 `:335-336` 具名委托构造先例） |
| 4 | `BattleComponent` 按需加出口 `battleHeartbeatTickSystem()`；`BattlePhaseHeartbeatDelegate` 保持具名顶层类、`LongConsumer` 形态不变 |

- 备选 A「`BattleSeed` 保留 delegate 但改携带 `LongFunction<LongConsumer>` 工厂，在图初始化阶段用 session 构造」：**否决**：`BattleSeed` 是 `InBattlePojo` 纯数据载体，携带函数工厂会破坏 POJO 贫血（4.1.1）与 `BattleSeed` 的 Javadoc 契约，且把装配逻辑塞进 pojo。
- 备选 B「`BattleHeartbeatTickSystem` 继续手写 new，但移到 `BattleGraphInitializer.initialize(session)` 里并直接持有 `BattleSession`」：**否决**：违反 `battle-single-track-di` 单轨目标态（战斗内组件 SHALL 由图构造），且 `BattleSession` 根对象被战斗内组件字段持有会撞 J9（纯全量硬门禁）。
- 备选 C「给 `BattleService` 注入进程级注册表快照，绕开传参」：**否决**：与 `线程归属与零额外加锁规则.md` 规则 4「越界写入缺口走 command 通道、不得用并发容器 / 快照兜底」相悖，且不能消除反查语义。

### D2 用两条无层次契约窄接口隔离跨族依赖

`check_cross_scope_dependency.py` 按「被引用目标类型的契约族（含 `extends` 继承链）」判定跨族引用；若 `BattleHeartbeatTickSystem`（将声明 `InBattleService`）直接以构造参数持有 `BattleService`（`ProcessService`），`cross_scope_dependency_allowlist.txt` 的 `BattleService|6|0|` 会 `REFS_INCREASE`（只减不增、不接受抬计数）。因此：

- 新增 `BattlePhaseTickSink.java`（`sceneserver/process/`，无层次契约窄接口）：`void advanceBattlePhase(BattleInfo battle, long now, BattlePhaseContextAccess context)`，由 `BattleService implements`。`BattleHeartbeatTickSystem` 只依赖该窄接口，脚本按目标类型契约族判定时无契约 → 不构成跨族边；同时满足 `ProcessLayerContractTest` 的单向依赖（pojo/service 不依赖上层实现）。
- 新增 `BattlePhaseContextAccess.java`（`sceneserver/battle/world/`，能力域窄接口，与 `BattleIdentityAccess` / `BattleUnitSpaceLookup` 同族）：暴露 `getFinishRules()` / `getMapNpcManager()` / `getBattleInfo()` / `startBattle()` / `setBattleFinishSink(...)`；新增 `BattlePhaseContextAccessImpl.java`（`sceneserver/battle/world/`，`@BattleScope`、`implements BattlePhaseContextAccess, InBattleService`，`@Inject` 注入 `BattleCapabilityBundle` / `BattleRuntimeState` / `BattleCommandAccess` 等已有图内组件）。`BattleService` 只以方法参数接收该窄接口，SHALL NOT 持有 per-battle 字段（A1 / `battle-state-datasource` 跨战斗隔离）。
- 这与批 A 的 `CreateBattleSink`、簇 B 的能力域窄接口形态一致；`BattleService` 实现窄接口不改变其 `ProcessService` 契约声明（恰好一个层次契约）。

### D3 C2 / C3 收口形态

`BattleService` 仍是 `ProcessService`、仍由 `SceneServiceConfiguration` 显式装配；变化只在方法参数：phase 链入口 `advanceBattlePhase(BattleInfo, long)` 增加 `BattlePhaseContextAccess context`，`handleLoadingPhase` / `handleInProgressPhase` / `finishBattle` / `broadcastBattleResult` / `reportFinishBattleToCentral` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` 等私有方法一路透传；`finishBattleById` / `markPlayerLoadComplete` 等公开入口由 battle 内调用方（`BattlePhaseAppService` / `BattlePlayerStateMessageService` / `BattleEntryAppService` / `AiHeroSelectTickSystem` / `BattleServiceFinishSink`）用已有 `capabilityBundle` / `runtimeState` 或 `execute(BattleSession)` 的 session 适配后传入。原有业务逻辑、参数校验与日志键 SHALL 逐字保留，只替换取数来源。`BattleServiceFinishSink` 可在 `bootstrapBattleWorldIfNeeded` 构造时携带 context，SHALL NOT 改 `BattleFinishSink` 接口签名（避免牵动 `BattleFinishRulesService`）。C3 的 `BattleEntryAppService:109` 由 `BattleEntryMessageService`（`@BattleScope`）把本场上下文传入 `enterBattle(...)`。

### D4 不改判据、不移动投递点、不追加基线

`offerCommand` / `submitCommand` / `executeInBattle` 投递点 SHALL 仍落在 `cross_thread_dispatch_allowlist.txt` 已登记 8 个文件内、各文件 `calls` 不增加；四套门禁脚本判据、`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`、`check_all.py` 第 3 / 4 / 13 / 14 步与 `openspec/config.yaml` 注入 SHALL 逐字不变。`cross_scope_dependency_allowlist.txt` 的 `BattleService|6|0|` 若因删除 `EnhancedBattleSessionManager` 字段令实测引用下降，SHALL 同步下调（只减不增）；SHALL NOT 追加条目或抬高计数。

### D5 新类落点与分批

新增 3 个文件（每个恰好一个顶层类型、无嵌套 / 匿名 / lambda / 方法引用 / switch，A10）：`BattlePhaseTickSink.java`（`sceneserver/process/`，窄接口、无层次契约）、`BattlePhaseContextAccess.java`（`sceneserver/battle/world/`，能力域窄接口、无层次契约）、`BattlePhaseContextAccessImpl.java`（`sceneserver/battle/world/`，`@BattleScope`、`implements BattlePhaseContextAccess, InBattleService`）。落 `battle/world/` 而非 `battle/manager/`：与既有能力域承载者同目录，避免新增「战斗包树内却属进程级」的契约作用域错位。修改的 `BattleHeartbeatTickSystem` SHALL 声明 `InBattleService`（满足 DI 覆盖率门禁），`scope_of()` 判 battle 与契约族一致。

批次：批 A / 批 B 簇 A+B / 簇 C C1（均已归档）→ **本 change（装配时序 + C2/C3）** → 批 C `BattleSessionRegistry` 降级 + 销 1 条 `thread_ownership_allowlist.txt`（85 → 84）→ 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块。每批独立验证、独立本地 commit、各批另开 change；本 change 内部按 4 个子阶段推进。

## Risks / Trade-offs

- [Risk] `@BattleScope` 图新增组件与 `@Inject` 构造器会触发 Dagger 依赖环或 `check_di_contract_coverage.py` 违规 → Mitigation：`BattlePhaseContextAccessImpl` 只注入已有图内窄接口 / 承载者，SHALL NOT 注入 `BattleSession` 根对象（类注释已写明会成环）；每子阶段跑 `check_di_contract_coverage.py` 与 `mvn -q -pl scene-server -Dtest=*ContractTest test`。
- [Risk] `BattleHeartbeatTickSystem` 声明 `InBattleService` 后持有 `BattleService` 会 `REFS_INCREASE` → Mitigation：按 D2 只依赖 `BattlePhaseTickSink` 窄接口，`check_cross_scope_dependency.py --self-test` 与 `CrossScopeDependencyContractTest` 实测，SHALL NOT 抬计数。
- [Risk] `BattleSeed` 删字段改构造签名会牵动 `BattleSessions`（测试工具）、`BattleGraphInitializer`、`BattleComponent` 与一批测试 → Mitigation：先改图内构造链再改 factory；保留 6 参构造器供测试；逐阶段跑 `BattleSessions` 相关定向测试。
- [Risk] `BattleService` 1460 行、方法签名改动牵动十余调用点与一批测试桩 → Mitigation：按「phase 链私有方法」与「公开入口 / 调用面」分两组子阶段，每组独立跑定向测试 + `check_all.py` 并单独本地 commit；改动前逐方法 grep 生产调用点。
- [Risk] 心跳委托改在图初始化阶段接线会改变 100ms 心跳的启动时序 → Mitigation：`BattleSession:1023` 的 `heartbeatTickDelegate.accept(nowMillis)` 与 `NoopLongConsumer` 兜底保持不变，`initialize(session)` 在 owner 线程启动前完成，跑 `BattleHeartbeatTickSystemTest` / `CreateBattleThreadStartOrderTest` / `BattleActorRuntimeTest` 验证。
- [Risk] 结构变更属 P1/P6，热更 patch 会失败 → Mitigation：按 `JVM热更友好编码规范` §3.2 走停服更新。
- [Risk] 本批仍未降级容器，线程归属基线不会自动到期 → Mitigation：在 proposal / tasks 的后续批次路线图显式登记批 C 销项判据，SHALL NOT 写成「已收口」。

## Migration Plan

1. **子阶段 1 图装配时序**：落 3 个新类，改 `BattleHeartbeatTickSystem` / `BattleSeed` / `BattleGraphInitializer` / `BattleSessionRuntimeFactory` / `BattleComponent`；验证图构造、心跳语义与 DI 覆盖率门禁。
2. **子阶段 2 phase 链私有方法**：`BattleService` 内部链加 `BattlePhaseContextAccess` 参数、`advanceBattlePhase` 经 `BattlePhaseTickSink` 接收；验证定向测试与全量门禁。
3. **子阶段 3 公开入口与调用面**：`finishBattleById` / `markPlayerLoadComplete` 等公开方法及 `BattlePhaseAppService` / `BattlePlayerStateMessageService` / `BattleServiceFinishSink` / `AiHeroSelectTickSystem` 等调用面与测试桩；删除 `EnhancedBattleSessionManager` 字段与装配点。
4. **子阶段 4 C3 与语义锁**：`BattleEntryAppService:109` 收口；`BattlePhaseContextWiringContractTest` 三个方法 + 真红验证；`check_all.py` 14/14、`openspec validate --strict`。
5. **回滚**：任何子阶段失败即回滚该子阶段本地 commit（不 push），保留前序成果；各子阶段独立 commit 便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单逐条核对（1-7 为 SOLID，8-21 为项目级约束）：

| # | 判定 | 说明 |
|---|---|---|
| 1 SRP | 满足 | 心跳系统只驱动 phase 推进、`BattleSeed` 只携带数据、上下文承载者只暴露本场能力域 |
| 2 OCP | 满足 | 通过新增 `@BattleScope` 组件与窄接口扩展，不改框架契约 |
| 3 LSP | 满足 | 不新增子类型覆盖行为 |
| 4 DIP | 满足 | 依赖 `BattlePhaseTickSink` / `BattlePhaseContextAccess` 窄接口，不依赖根对象或进程级注册表实现 |
| 5 ISP | 满足 | 两条窄接口各只暴露本阶段需要的能力，不新增臃肿接口 |
| 6 LoD | 满足 | 消除 `BattleService` → `EnhancedBattleSessionManager` → registry 的长链穿透 |
| 7 CARP | 满足 | 用构造器注入组合，不靠继承复用 |
| 8 A1 | 满足 | `BattleSession` 职责边界不变；`BattleService` SHALL NOT 持有 per-battle 字段；线程边界仍在全局 actor 命令通道 |
| 9 A2 | 满足 | 无 Spring 容器注解、`@Bean`、`getInstance()`、容器反查；沿用编译期 DI 图与显式装配，`@BattleScope` 单轨目标态 |
| 10 A3 | 不适用 | 不新建虚拟线程 / 调度器，沿用既有 `BattleActorRuntime` |
| 11 A4 | 不适用 | 不触碰 Nacos / 服务发现 |
| 12 A5 | 不适用 | 不改 `(namespace, msgId)` 路由归属 |
| 13 A6 | 满足 | 对齐 C++ 单主线程 + 每战斗一 actor 语义，不照抄死代码，不引入 Java 自造兜底 |
| 14 A7 | 不适用 | 不涉及 objGuid / objIdx 规则 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 不适用 | 不写 `cpp_lastwar` / `unity_lastwar`，不引用新行号 |
| 17 A10 | 满足 | 3 个新文件各一顶层类型、无嵌套 / 匿名 / lambda / 方法引用 / switch；`check_hotswap_shape.py` 验证 |
| 18 A10 / P1-P6 | 满足 | 结构变更在 Impact / Risks 标注，走停服更新不走 patch |
| 19 A10 / J1-J9 | 满足 | `BattlePhaseContextAccessImpl` 恰好一个层次契约、类名与层次一致；无 `static final` 常量（J1）、无 `transient`（J4）、实体 setter 调用不新增（J7）、不新增业务 `*Utils`（J8）、不持有 `BattleSession` 根对象字段（J9 纯全量硬门禁）；`check_layer_hygiene.py` 第 11 步验证 |
| 20 A10 / 规模 | 满足 | `BattleService` 现 1460 行低于 2000、改动 SHALL NOT 抬高有效行数；`check_java_size.py --all` 验证，不向 `java_size_allowlist.txt` 追加 |
| 21 A10 / J10 | 满足 | 以无层次契约窄接口隔离跨族依赖，不新增跨契约族持久字段；`check_cross_scope_dependency.py --self-test` + `CrossScopeDependencyContractTest` 验证，计数只减不增下调 |
