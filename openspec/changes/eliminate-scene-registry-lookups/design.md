# Design

## Context

现状与动机见 proposal.md - Why。补充本设计所需的实测上下文：

- `BattleService`（`sceneserver/process/`，1460 行，`ProcessService`）持有 `EnhancedBattleSessionManager`，18 处读点分散在 `joinBattle` / `findBattleForEnter` / `handlePlayerDisconnection` / `trySelectHero` / `handleInProgressPhase` / `finishBattleById` / `finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` / `getActiveBattleCount` / `getPlayerBattleStats` 等方法；其中 `handleInProgressPhase` / `finishBattle` / `broadcastBattleResult` / `buildFinishBattleReport` / `enterInProgress` / `bootstrapBattleWorldIfNeeded` **已接收 `BattleInfo battle` 参数**，却仍按 `battle.getBattleId()` 反查 `BattleSession`。
- `battle/*` 包有 14 处 `battleService.getUserBattle(userId)`（`BattleCombatAppService`、`BattleMovementMessageService`、`BattlePhaseAppService`、`BattlePlayerStateMessageService` 等），经进程级 service 间接落到 `userToBattle` 表；同一批文件里已有 `capabilityBundle.getBattleInfo()` 的先例（`BattlePlayerStateMessageService:1996`），与 `battle-state-datasource` spec 的「每场战斗唯一数据源、只读视图」一致。
- `BattleMessageParser.resolveBattleIdByUser` 的活跃调用方是 `UserBattleIdResolver`（`util/`），最终由入站解析链使用；`BattleEntryAppService` 重连快照处另有 1 处 `getBattleSession`。
- `BattleEntryAppService.handlePlayerDisconnect` 全库 `.handlePlayerDisconnect(` 零命中（只有声明），是死代码；它同时是 `cross_thread_dispatch_allowlist.txt` 中 `BattleEntryAppService|cross-thread|1` 的唯一投递调用点。
- `check_cross_thread_dispatch.py` 的 `UNDECLARED_DISPATCH` / `CALLS_INCREASE` / `STALE` 是硬判据，`CrossThreadDispatchContractTest#scenarioS2_gateKeepsFullJudgement` 逐字锁定 `MAX_KNOWN_IN_BATTLE_ENTRIES = 0` 等形态；`cross-thread-dispatch-only` spec 明确「基线条目只减不增、新增违规不接受基线豁免」。因此**放宽门禁不是可选路径**。
- 批 A 已交付 `scene-inbound-global-actor-dispatch`：`CreateBattleCommand` / `RouteInboundBattleMessageCommand` + 3 个进程级窄接口，是本 change 复用「具名命令 + 窄接口」形态的先例。

## Goals / Non-Goals

**Goals:**

- 把 21 处直接读点（`BattleService` 18 + `BattleEntryAppService` 2 + `BattleMessageParser` 1）与 14 处间接 `getUserBattle` 调用面收敛到本场战斗数据源或 owner 线程具名命令，使战斗线程不再反查进程级注册表。
- 删除死代码并经 `STALE` 销掉 1 条第 13 步基线条目（9 → 8），全程不改门禁判据、不追加 / 抬高任何基线。
- 用语义锁把「恢复反查」「追加基线 / 改空判据」「恢复死方法 / 基线条目」三类回退变成真红。

**Non-Goals:**

- 不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`。
- 不改 `check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` 判据，不改 `cross-thread-dispatch-only` 等既有 spec 的 Requirement，不改 `check_all.py` 步骤数。
- 不改协议线格式、消息 ID、战斗数值、C++ 对齐结论；不改 `BattleSession` 职责边界与四层契约体系；不引入新线程、调度器或请求-响应同步原语。

## Decisions

### D1 按三簇分类处置，不搞一次性全库替换

| 簇 | 实测 | 处置 |
|---|---|---|
| A 死代码 | `BattleEntryAppService.handlePlayerDisconnect`（1 读点 + 1 投递点，零调用点） | 删除方法，基线经 `STALE` 销项 |
| B battle 内间接反查 | `battle/*` 14 处 `battleService.getUserBattle(userId)` | 改用本场战斗 `@BattleScope` 数据源只读视图 / `BattleCapabilityBundle` 窄接口（`battle-state-datasource` spec 口径） |
| C 进程级 service 自身反查 | `BattleService` 18 处、`BattleEntryAppService` 重连 1 处、`BattleMessageParser` 1 处 | 已带 `BattleInfo` 参数的方法由调用方补传战斗内上下文 / 能力域窄接口；确需跨作用域的由 owner 线程具名命令或进程级窄接口完成 |

- 备选「把 `BattleService` 整体改为 `@BattleScope` per-battle 实例」：**否决**：1460 行、`ProcessService` 且被 `ProcessSingletonModule` / `BattleGraphInitializer` 装配，改作用域会牵动 DI 图与 `battle-single-track-di` 目标态，远超本批。
- 备选「全部读点改成投递全局命令并等待结果」：**否决**：`ProcessGlobalCommand` 是 fire-and-forget，同步返回查表结果需要 Future 请求-响应，与 `cross-thread-dispatch-only` 的「SHALL NOT 提供内联执行能力」相悖。
- 备选「放宽第 13 步基线口径，允许登记新投递文件」：**否决**：`CrossThreadDispatchContractTest` 与 `cross-thread-dispatch-only` spec 把「只减不增 / 新增违规不接受豁免」锁为硬判据，放宽等于改 spec + 语义锁 + config 注入点，属另一量级 change；批 B 用「不移动投递点所在文件」满足门禁。

### D2 不改判据、不移动投递点（对归档路线图「第 13 步基线口径调整」的订正）

归档批 A 的路线图曾写「批 B 第 13 步基线口径调整」。本轮实证后改为：**口径无需调整，只需销项**。实施 SHALL 保证 `offerCommand` / `submitCommand` / `executeInBattle` 调用点仍落在 `cross_thread_dispatch_allowlist.txt` 已登记的 9 个文件内、各文件 `calls` 不增加；删除死方法后 `BattleEntryAppService` 条目由门禁 `STALE` 检出并销项（9 → 8）。`check_cross_thread_dispatch.py` 判据、`CrossThreadDispatchContractTest` 三处语义锁、`check_all.py` 第 13 步与 `openspec/config.yaml` 注入 SHALL 逐字不变。

### D3 battle 内上下文取自本场唯一数据源

簇 B 的 14 处 SHALL 改为使用 `@BattleScope` 编译期图注入的 `BattleInfo` 只读视图或 `BattleCapabilityBundle` 的能力域窄接口，与 `battle-state-datasource` spec「业务侧只持主键 / 只读视图」「SHALL NOT 提供按战斗标识反查其它战斗实例的入口」一致；SHALL NOT 借 `BattleService` 再绕回 `EnhancedBattleSessionManager`。这同时消除 J9（不得持有 `BattleSession` 根对象）与 J10（跨契约族引用须发布后只读）的风险面。

### D4 `BattleMessageParser` / `UserBattleIdResolver` 的收口形态

`resolveBattleIdByUser` 的调用方在入站解析链（连接线程）。SHALL 由批 A 已建立的 `RouteInboundBattleMessageCommand` 在 owner 线程解析出 battleId 后，经无层次契约的进程级窄接口提供给 `UserBattleIdResolver`；`BattleMessageParser` SHALL NOT 再持有 `EnhancedBattleSessionManager` 字段。若实施实证该链无生产调用点，则按簇 A 的死代码口径删除，SHALL NOT 保留「暂时不用」的空壳。

### D5 新类落点与分批

预期**不新增生产类**：簇 B/C 主要改方法参数与调用面，复用既有 `@BattleScope` 图与批 A 的窄接口形态。若实施中发现确需一个承载者，SHALL 落在 `sceneserver/process/`（进程级窄接口 / 具名 `ProcessGlobalCommand`，继承 `ProcessPojo`）或 `sceneserver/battle/world/`（`InBattleDao` / `InBattleService` 承载者），并在 tasks 里显式命名文件、声明恰好一个层次契约；SHALL NOT 落在 `battle/manager/` 以免新增契约作用域错位。新文件各一顶层类型、无嵌套 / 匿名 / lambda / 方法引用 / switch（A10）。

批次：批 A（已归档）→ 批 B（本 change，消除反查 + 销 1 条第 13 步基线）→ 批 C `BattleSessionRegistry` 降级 + 销 1 条 `thread_ownership_allowlist.txt`（85 → 84）→ 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块。每批独立验证、独立本地 commit、各批另开 change；本 change 内部按簇 A/B/C 分 3 个子阶段。

### D6 不改门禁、不扩基线

SHALL NOT 修改任何 `scripts/ci/*.py` 判据，SHALL NOT 向 `cross_thread_dispatch_allowlist.txt` / `thread_ownership_allowlist.txt` / `cross_scope_dependency_allowlist.txt` / `java_size_allowlist.txt` 追加条目或抬高计数；`cross_thread_dispatch_allowlist.txt` 只经 `STALE` 销项收缩（9 → 8）。

## Risks / Trade-offs

- [Risk] `BattleService` 1460 行、方法签名改动会牵动大量定向测试与装配点 → Mitigation：按簇分 3 个子阶段，每阶段独立跑定向测试 + `check_all.py` 并单独本地 commit；改动前逐方法 grep 生产调用点，不靠运行期暴露。
- [Risk] 簇 B 改用 `@BattleScope` 数据源后，若调用方尚未接入图注入会编译失败或拿到 null → Mitigation：先实证 14 处调用方各自的构造注入形态（`BattleGraphInitializer` / `ProcessSingletonModule`），按现有 `capabilityBundle.getBattleInfo()` 先例接线，逐个跑对应定向测试。
- [Risk] 删除死方法后基线 `STALE` 销项，若实施中又不小心在别处新增 `offerCommand` 会立刻 `UNDECLARED_DISPATCH` → Mitigation：每子阶段跑 `check_cross_thread_dispatch.py` 与 `check_all.py` 第 13 步；投递点文件清单在 tasks 里固定。
- [Risk] 方法参数注入 `BattleInfo` / 能力域窄接口可能触发 J10 跨契约族非只读目标判定 → Mitigation：只传只读视图 / 主键，不新增跨族持久字段；`check_cross_scope_dependency.py --self-test` + `CrossScopeDependencyContractTest` 实测，SHALL NOT 新增基线条目或加锁放行。
- [Risk] 结构变更（方法签名 / 字段 / `implements`）属 P1/P6，热更 patch 会失败 → Mitigation：按 `JVM热更友好编码规范` §3.2 走停服更新。
- [Risk] 本批未降级容器，线程归属基线不会自动到期 → Mitigation：在 proposal / tasks 的后续批次路线图显式登记批 C 销项判据，SHALL NOT 写成「已收口」。

## Migration Plan

1. **子阶段 1 簇 A 死代码与基线销项**：删除 `BattleEntryAppService.handlePlayerDisconnect`，销 `cross_thread_dispatch_allowlist.txt` 对应条目（9 → 8）；验证第 13 步门禁 `violations=0 stale=0` 与定向测试。
2. **子阶段 2 簇 B battle 内调用面**：14 处 `getUserBattle` 改为本场数据源只读视图 / 能力域窄接口；验证 `BattleCombatAppService` / `BattleMovementMessageService` / `BattlePhaseAppService` / `BattlePlayerStateMessageService` 相关定向测试与第 11 / 14 步门禁。
3. **子阶段 3 簇 C 进程级 service 与解析链**：`BattleService` 18 处、`BattleEntryAppService` 重连 1 处、`BattleMessageParser` 1 处收口；验证 `BattleMessageParserTest` 等定向测试与全量回归。
4. **语义锁与最终验证**：`BattleContextLookupEliminationContractTest` 三个方法 + 真红验证；`check_all.py` 14/14、`openspec validate --strict`。
5. **回滚**：任何子阶段失败即回滚该子阶段本地 commit（不 push），保留前序成果；各子阶段独立 commit 便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单逐条核对（1-7 为 SOLID，8-21 为项目级约束）：

| # | 判定 | 说明 |
|---|---|---|
| 1 SRP | 满足 | 各簇只改自己职责内的取数形态；`BattleService` 不再兼做进程级注册表反查门面 |
| 2 OCP | 满足 | 通过复用既有 `@BattleScope` 数据源与批 A 窄接口扩展，不改框架契约 |
| 3 LSP | 满足 | 不新增子类型覆盖行为 |
| 4 DIP | 满足 | battle 内依赖能力域窄接口 / 只读视图，不依赖进程级 `EnhancedBattleSessionManager` 实现 |
| 5 ISP | 满足 | 复用既有能力域窄接口，不新增臃肿接口 |
| 6 LoD | 满足 | 消除 `battleService` → `EnhancedBattleSessionManager` → registry 的长链穿透 |
| 7 CARP | 满足 | 用构造器注入组合，不靠继承复用 |
| 8 A1 | 满足 | `BattleSession` 完全不动，无门禁模板 / 业务算法回添 |
| 9 A2 | 满足 | 无 Spring 容器注解、`@Bean`、`getInstance()`、容器反查；沿用编译期 DI 图与显式装配 |
| 10 A3 | 不适用 | 不新建虚拟线程 / 调度器 |
| 11 A4 | 不适用 | 不触碰 Nacos / 服务发现 |
| 12 A5 | 不适用 | 不改 `(namespace, msgId)` 路由归属 |
| 13 A6 | 满足 | 删除零调用点死代码，不照抄 C++ 无调用点逻辑，不引入 Java 自造兜底 |
| 14 A7 | 不适用 | 不涉及 objGuid / objIdx 规则 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 不适用 | 不写 `cpp_lastwar` / `unity_lastwar`，不引用新行号 |
| 17 A10 | 满足 | 预期不新增生产类；确需新增时按 D5 落点与命名规则，各一顶层类型、无嵌套 / 匿名 / lambda / 方法引用 / switch，`check_hotswap_shape.py` 验证 |
| 18 A10 / P1-P6 | 满足 | 结构变更在 Impact / Risks 标注，走停服更新不走 patch |
| 19 A10 / J1-J9 | 满足 | 不新增四层后缀业务类、无 `static final` 常量（J1）、无 `transient`（J4）、实体 setter 调用不新增且状态写走具名入口（J7）、不新增业务 `*Utils`（J8）、不持有 `BattleSession` 根对象字段（J9 纯全量硬门禁）；`check_layer_hygiene.py` 第 11 步验证 |
| 20 A10 / 规模 | 满足 | `BattleService` 现 1460 行低于 2000，改动 SHALL NOT 抬高有效行数；`check_java_size.py --all` 验证，不向 `java_size_allowlist.txt` 追加 |
| 21 A10 / J10 | 满足 | 只传只读视图 / 主键，不新增跨契约族持久字段；`check_cross_scope_dependency.py --self-test` + `CrossScopeDependencyContractTest` 验证，不新增基线条目 / 不抬高计数 / 不加锁 |
