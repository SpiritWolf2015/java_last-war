# Design

## Context

现状与动机见 proposal.md - Why。补充本设计所需的实测上下文：

- `BattleService`（`sceneserver/process/`，1460 行，`ProcessService`）由 `SceneServiceConfiguration` 显式装配（非 Dagger 图构造），持有 `EnhancedBattleSessionManager` 字段；16 处直接反查分散在 `joinBattle` / `findBattleForEnter` / `getBattleInfo` / `getUserBattle` / `handlePlayerDisconnection` / `trySelectHero` / `handleInProgressPhase` / `finishBattleById` / `finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` / `getActiveBattleCount` / `getPlayerBattleStats` 等方法；其中 `handleInProgressPhase` / `finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` **已接收 `BattleInfo battle` 参数**却仍按 `battle.getBattleId()` 反查 `BattleSession`。
- `BattleService` 的调用面：`BattleEntryAppService`（进程级入口）、`BattlePhaseAppService` / `BattlePlayerStateMessageService` / `BattleCombatAppService`（`@BattleScope` `InBattleService`，已注入 `capabilityBundle` / `runtimeState`）、`AiHeroSelectTickSystem`、`BattleServiceFinishSink`、`BattleEntryMessageService`（`@BattleScope` `InBattleService`，薄委托到 `BattleEntryAppService.enterBattle`）。批 B 簇 B 已验证这些 battle 组件可用 `capabilityBundle.getBattleInfo()` / `runtimeState.getBattleInfo()`。
- `BattleMessageParser`（`util/`，`ProcessService`）的 `extractBattleIdFromMessage` 全库仅 4 处**测试**调用（`BattleMessageParserTest`），生产零调用点；`battleIdResolvers` 表与 `UserBattleIdResolver` / `CreateBattleBattleIdResolver` / `resolveBattleIdByUser` 因此只在测试存活；`BattleMessageParser` 的 `@Inject` 构造接收 `EnhancedBattleSessionManager`，装配点在 `SceneRuntimeConfiguration:63`。
- `BattleEntryAppService.enterBattle` 的重连分支（`:109`）用 `getBattleSession(battleId)` 发 `sendReconnectHeroPrivateSnapshots`；`BattleEntryMessageService` 是 `@BattleScope` 组件，调用链已在 battle 线程。
- 门禁现状：`cross_thread_dispatch_allowlist.txt` 8 条（簇 A 销项后）、`thread_ownership_allowlist.txt` 85 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|`（簇 B 下调后）。`CrossThreadDispatchContractTest` 与 `CrossScopeDependencyContractTest` 锁定判据与真实仓库零违规。
- 批 A / 批 B 已交付 `scene-inbound-global-actor-dispatch` 与 `battle-context-lookup-elimination` 两个主 spec；`process-global-actor` spec 的「战斗线程不反查全局注册表」、`battle-state-datasource` spec 的「每场战斗唯一数据源」是本 change 的依据。

## Goals / Non-Goals

**Goals:**

- 把 `BattleService` 16 处 + `BattleEntryAppService` 1 处 + 解析链 1 处对 `BattleSessionRegistry` 的直接 / 间接反查收敛为调用方传入的本场上下文，删除仅测试存活的解析链死代码。
- 保持第 13 步 / 第 3 步门禁判据、两份基线（8 / 85 条）与 `check_all.py` 步骤数不变；`cross_scope_dependency_allowlist.txt` 只经只减不增下调。
- 用语义锁把「恢复直接反查」「恢复解析链死代码」「追加基线 / 改空判据」三类回退变成真红。

**Non-Goals:**

- 不动 `getUserNetInfo` 2 处（属 `UserNetRegistry`，归批 D）、不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）。
- 不改 `BattleService` 的 `ProcessService` 契约声明与其进程级单例装配形态；不改 `BattleEntryAppService` 的契约作用域错位（存量，另开批次）。
- 不改任何 `scripts/ci/*.py` 判据、`check_all.py` 步骤数或既有 spec 的 Requirement；不改协议线格式、消息 ID、战斗数值、C++ 对齐结论；不改 `BattleSession` 职责边界与四层契约体系；不引入新线程、调度器或请求-响应同步原语。

## Decisions

### D1 按三簇分处置，不搞一次性全库替换

| 簇 | 实测 | 处置 |
|---|---|---|
| C1 解析链死代码 | `extractBattleIdFromMessage` 生产零调用点、4 处测试调用；`battleIdResolvers` / `UserBattleIdResolver` / `CreateBattleBattleIdResolver` / `resolveBattleIdByUser` | 删除生产死代码与 `BattleMessageParser` 的管理器字段 / 构造参数，同步调整装配点与 `BattleMessageParserTest` |
| C2 `BattleService` 上下文参数化 | 16 处直接反查，1460 行 service，十余调用点 | 方法签名增加本场上下文参数（`BattleCapabilityBundle` / `BattleInfo` / `BattleSession` / 能力域窄接口），由 `@BattleScope` 调用方传入；删除 `EnhancedBattleSessionManager` 反查字段 |
| C3 重连快照读点 | `BattleEntryAppService:109` 1 处 | 由 `BattleEntryMessageService`（battle 线程）传入本场上下文，或经能力域窄接口发快照 |

- 备选「把 `BattleService` 整体改为 `@BattleScope` per-battle 实例」：**否决**：1460 行、`ProcessService` 且由 `SceneServiceConfiguration` 显式装配，牵动 `ProcessSingletonModule` / `BattleGraphInitializer` 与 `battle-single-track-di` 目标态，远超本批。
- 备选「全部读点改成投递全局命令并等待结果」：**否决**：`ProcessGlobalCommand` 是 fire-and-forget，同步返回查表结果需 Future 请求-响应，与 `cross-thread-dispatch-only` 的「SHALL NOT 提供内联执行能力」相悖。
- 备选「放宽第 13 步基线口径」：**否决**：`CrossThreadDispatchContractTest` 与 `cross-thread-dispatch-only` spec 把「只减不增」锁为硬判据；本 change 用「不移动投递点所在文件」满足门禁。

### D2 `BattleService` 只接收本场上下文参数，保持进程级单例

`BattleService` 仍是 `ProcessService`、仍由显式装配入口构造；变化只在方法参数：battle 内调用方（`BattlePhaseAppService` / `BattlePlayerStateMessageService` / `BattleCombatAppService` / `BattleEntryMessageService` 等）用已有的 `capabilityBundle` / `runtimeState` 传入本场 `BattleInfo` 或能力域窄接口，`BattleCommand` 子类可用 `execute(BattleSession session)` 已有的 session。SHALL NOT 让 `BattleService` 持有任何 per-battle 字段（否则违反 A1 / `battle-state-datasource` 的跨战斗隔离）。方法内原有业务逻辑、参数校验与日志键 SHALL 逐字保留，只替换取数来源。

### D3 解析链死代码按簇 A 的既有口径删除

`extractBattleIdFromMessage` 生产零调用点，其策略表与 3 个 resolver 只在 `BattleMessageParserTest` 存活。SHALL 删除 `battleIdResolvers` 字段、`UserBattleIdResolver.java` / `CreateBattleBattleIdResolver.java`、`resolveBattleIdByUser`、`extractBattleIdFromMessage`，并去掉 `BattleMessageParser` 的 `EnhancedBattleSessionManager` 字段与构造参数；`SceneRuntimeConfiguration:63` 装配点、`BattleMessageParserTest` 的 4 个相关用例同步调整。`userIdResolvers` 的 `CreateBattleUserIdResolver` / `NullUserIdResolver` 属活跃解析链，SHALL 保留。删除 SHALL NOT 留下空壳方法或「暂时不用」的字段。

### D4 不改判据、不移动投递点、不追加基线

`offerCommand` / `submitCommand` / `executeInBattle` 投递点 SHALL 仍落在 `cross_thread_dispatch_allowlist.txt` 已登记的 8 个文件内、各文件 `calls` 不增加；`check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` 判据、`CrossThreadDispatchContractTest` 三处语义锁、`check_all.py` 第 13 步与 `openspec/config.yaml` 注入 SHALL 逐字不变。`cross_scope_dependency_allowlist.txt` 的 `BattleService|6|0|` 若因删字段令实测引用下降，SHALL 同步下调（只减不增），SHALL NOT 追加条目或抬高计数。

### D5 新类落点与分批

预期**不新增生产类**：C2 主要改方法签名与调用面，C1 是删除，C3 复用 `BattleEntryMessageService` 的既有本场上下文。若实施中发现确需一个承载者，SHALL 落在 `sceneserver/process/`（进程级窄接口 / 具名 `ProcessGlobalCommand`，继承 `ProcessPojo`）或 `sceneserver/battle/world/`（`InBattleDao` / `InBattleService` 承载者），并在 tasks 里显式命名文件、声明恰好一个层次契约；SHALL NOT 落在 `battle/manager/` 以免新增契约作用域错位。新文件各一顶层类型、无嵌套 / 匿名 / lambda / 方法引用 / switch（A10）。

批次：批 A（已归档）→ 批 B 簇 A+B（已归档）→ **簇 C（本 change）** → 批 C `BattleSessionRegistry` 降级 + 销 1 条 `thread_ownership_allowlist.txt`（85 → 84）→ 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块。每批独立验证、独立本地 commit、各批另开 change；本 change 内部按 C1 / C2 / C3 分 3 个子阶段。

### D6 不改门禁、不扩基线

SHALL NOT 修改任何 `scripts/ci/*.py` 判据，SHALL NOT 向 `cross_thread_dispatch_allowlist.txt` / `thread_ownership_allowlist.txt` / `java_size_allowlist.txt` 追加条目或抬高计数；`cross_scope_dependency_allowlist.txt` 只经 `STALE_COUNTS` 下调收缩。

## Risks / Trade-offs

- [Risk] `BattleService` 1460 行、方法签名改动牵动十余调用点与一批定向测试桩 → Mitigation：按 C1 / C2 / C3 分 3 个子阶段，C2 内再按「已带 `BattleInfo` 参数的 6 个方法」与「其余方法」分两小组，每阶段独立跑定向测试 + `check_all.py` 并单独本地 commit；改动前逐方法 grep 生产调用点。
- [Risk] 调用方尚未接入 `@BattleScope` 上下文会编译失败或拿到 null → Mitigation：优先复用簇 B 已验证的 `capabilityBundle` / `runtimeState` 字段；`BattleCommand` 子类用 `execute(BattleSession session)` 的 session；逐个跑对应定向测试。
- [Risk] 删除 `EnhancedBattleSessionManager` 字段后 `check_di_contract_coverage.py` / `cross_scope_dependency_allowlist.txt` 计数变化 → Mitigation：每子阶段跑 `check_cross_scope_dependency.py --self-test` + `CrossScopeDependencyContractTest`，实测下降则同步下调计数，SHALL NOT 追加条目。
- [Risk] `BattleEntryAppService` 声明 `ProcessService` 却被 battle 线程调用（契约作用域错位存量）→ Mitigation：本 change 只消除读点，不动契约声明，SHALL NOT 静默扩范围；在归档说明登记为后续批次。
- [Risk] 方法参数注入本场上下文可能触发 J10 跨契约族非只读目标判定 → Mitigation：只传只读视图 / 主键 / 能力域窄接口，不新增跨族持久字段；`check_cross_scope_dependency.py` 与 `CrossScopeDependencyContractTest` 实测。
- [Risk] 结构变更（方法签名 / 字段 / `implements`）属 P1/P6，热更 patch 会失败 → Mitigation：按 `JVM热更友好编码规范` §3.2 走停服更新。
- [Risk] 本批仍未降级容器，线程归属基线不会自动到期 → Mitigation：在 proposal / tasks 的后续批次路线图显式登记批 C 销项判据，SHALL NOT 写成「已收口」。

## Migration Plan

1. **子阶段 C1 解析链死代码**：删除 C1 清单的生产死代码与 `BattleMessageParser` 管理器字段 / 构造参数，调整 `SceneRuntimeConfiguration` 与 `BattleMessageParserTest`；验证第 13 步 / 第 3 步门禁与定向测试。
2. **子阶段 C2 上下文参数化（两组）**：先改 6 个已带 `BattleInfo` 参数的方法，再改其余方法；每组同步改调用点与测试桩，验证定向测试与全量门禁。
3. **子阶段 C3 重连快照读点**：`BattleEntryAppService:109` 收口；验证 `CreateBattleThreadStartOrderTest` / `BattleServiceSelectRunePhaseTest` 等。
4. **语义锁与最终验证**：`BattleServiceContextOwnershipContractTest` 三个方法 + 真红验证；`check_all.py` 14/14、`openspec validate --strict`。
5. **回滚**：任何子阶段失败即回滚该子阶段本地 commit（不 push），保留前序成果；各子阶段独立 commit 便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单逐条核对（1-7 为 SOLID，8-21 为项目级约束）：

| # | 判定 | 说明 |
|---|---|---|
| 1 SRP | 满足 | `BattleService` 不再兼做进程级注册表反查门面；解析器只保留 userId 表驱动职责 |
| 2 OCP | 满足 | 通过复用既有 `@BattleScope` 上下文与批 A/B 窄接口扩展，不改框架契约 |
| 3 LSP | 满足 | 不新增子类型覆盖行为 |
| 4 DIP | 满足 | 依赖能力域窄接口 / 只读视图，不依赖进程级 `EnhancedBattleSessionManager` 实现 |
| 5 ISP | 满足 | 复用既有能力域窄接口，不新增臃肿接口 |
| 6 LoD | 满足 | 消除 `BattleService` → `EnhancedBattleSessionManager` → registry 的长链穿透 |
| 7 CARP | 满足 | 用方法参数组合传入上下文，不靠继承复用 |
| 8 A1 | 满足 | `BattleSession` 完全不动，无门禁模板 / 业务算法回添；`BattleService` SHALL NOT 持有 per-battle 字段 |
| 9 A2 | 满足 | 无 Spring 容器注解、`@Bean`、`getInstance()`、容器反查；沿用编译期 DI 图与显式装配 |
| 10 A3 | 不适用 | 不新建虚拟线程 / 调度器 |
| 11 A4 | 不适用 | 不触碰 Nacos / 服务发现 |
| 12 A5 | 不适用 | 不改 `(namespace, msgId)` 路由归属 |
| 13 A6 | 满足 | 删除仅测试存活的无调用点死代码，不照抄 C++ 无调用点逻辑，不引入 Java 自造兜底 |
| 14 A7 | 不适用 | 不涉及 objGuid / objIdx 规则 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 不适用 | 不写 `cpp_lastwar` / `unity_lastwar`，不引用新行号 |
| 17 A10 | 满足 | 预期不新增生产类；确需新增时按 D5 落点与命名规则，各一顶层类型、无嵌套 / 匿名 / lambda / 方法引用 / switch，`check_hotswap_shape.py` 验证 |
| 18 A10 / P1-P6 | 满足 | 结构变更在 Impact / Risks 标注，走停服更新不走 patch |
| 19 A10 / J1-J9 | 满足 | 不新增四层后缀业务类、无 `static final` 常量（J1）、无 `transient`（J4）、实体 setter 调用不新增且状态写走具名入口（J7）、不新增业务 `*Utils`（J8）、不持有 `BattleSession` 根对象字段（J9 纯全量硬门禁）；`check_layer_hygiene.py` 第 11 步验证 |
| 20 A10 / 规模 | 满足 | `BattleService` 现 1460 行低于 2000，改动 SHALL NOT 抬高有效行数；`check_java_size.py --all` 验证，不向 `java_size_allowlist.txt` 追加 |
| 21 A10 / J10 | 满足 | 只传只读视图 / 主键 / 能力域窄接口，不新增跨契约族持久字段；`check_cross_scope_dependency.py --self-test` + `CrossScopeDependencyContractTest` 验证，计数只减不增下调 |
