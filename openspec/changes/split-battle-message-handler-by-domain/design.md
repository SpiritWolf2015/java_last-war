## Context

### 目标类实测（`VirtualThreadBattleMessageHandler.java`，646 行）

| 项 | 实测值 |
|---|---|
| 注解 / 契约 | `@BattleScope` + `implements InBattleService` |
| 注入依赖 | `@Inject` 构造器 8 个：`battleSession`、`battleService`、`battleGoodsService`、`battleRecoveryAppService`、`battleSpecialActionAppService`、`battleCombatAppService`、`battleEntryAppService`、`battlePhaseAppService` |
| 方法构成 | 34 个 public/protected = **22 个 `handleXxx` 业务入口** + 11 个 `EnterBattleResult` 访问器 + 1 个构造器（design 的「33 个」为 2026-11-06 快照） |
| 方法体形态 | 基本为「参数校验 + 单行委托到 AppService」，业务逻辑已在 8 个 AppService |
| 调用点 | 93 处：生产 26（25 个 `*MessageHandler` 各 1 处 + 类内部 2 处自调用）/ 测试 67 |
| 测试 | 8 个定向测试类约 32 个 `@Test`；`BattleMessageHandlerDispatchTest` 24 处、`GoodsAbsorbTest` 19 处最重 |
| 装配 | `BattleComponent` / `BattleMessageRoutingModule`（`@Binds @IntoMap @IntKey` 4 张表）/ `GuideBattleMessageRoutingModule` / `SpringBridgeModule`；Dagger 编译期生成各 handler `_Factory` |

### 逐方法 → 委托目标矩阵（python 逐文件实测）

| 委托目标 | 方法数 | 方法 |
|---|---|---|
| `battleEntryAppService` | 1 | `handleAskEnterBattle` |
| `battleService` | 10 | 选英雄 / 符文 / 加载完成 / 祭坛 / 引导 / 断线 / 结束 等 |
| `battleGoodsService` | 4 | `handleBuyGoods` / `handleUseGoods` / `handleSellGoods` / `handleMoveGoods` |
| `battleRecoveryAppService` | 1 | `handleBuyRebornHero` |
| `battleSpecialActionAppService` | 2 | `handleAbsorbMonster` / `handleGasExplosion` |
| `battleCombatAppService` | 2 | `handlePlayerAttack` / `handleLockTarget` |
| 经 `session.getMovementAppService()` | 2 | `handleMoveToPosition` / `handleStopMove` |

补充实测：`handlePlayerMove` 走 `resolveBattleSession` + `session.getMovementAppService()`，归移动组；
`battlePhaseAppService` 注入但 22 个方法体无直接 `battlePhaseAppService.` 调用（经 `battleService` 间接或已退化，实施时核实是否可移除）。

### 连带约束（来自本项目既有定稿）

- **P0-1**：四个层次契约接口永久空标记，新 service 仍 `implements InBattleService`，不要求实现方法。
- **P1-4 门禁**：`BattleLayerContractTest.everyContractImplementorIsRegistered` 会强制任何
  `implements InBattleService` 的 public 类登记进 `SERVICE_CLASSES`；新增 7 个类必须同步登记。
- `BattleLayerContractTest:543-546` `upperLayersDoNotBypassServiceBoundary` 对
  `VirtualThreadBattleMessageHandler.class.getDeclaredFields()` 有「不含 `EnhancedBattleSessionManager`」断言。
- 规则 §4：非 tick 业务服务落 `battle/system/*Service`、`*AppService`、`battle/world/*Service`；
  现有 8 个能力域包（`entry/goods/combat/phase/recovery/action/move/service`）即天然落点。
- 禁止自造进程级全局反查表；7 个 service 均为 `@BattleScope`，由本场对象图持有并注入本场 `BattleSession`。

## Goals / Non-Goals

**Goals**：把「22 个方法按职责拆分」定稿为可执行、可分批、可逐批验证的方案；
逐方法归属、新类落点、共享元素、装配 / 测试 / 门禁影响、分批顺序全部写实。

**Non-Goals**：本轮**不实施**、不改任何 Java 代码 / 主 spec / 契约测试 / 生产行为、
不跑 `mvn`、不归档；不顺手做 P1-3 / P1-5 / P2-6 等其它候选。

## Decisions

### D1 · 拆分粒度：7 个能力域 service，22 个方法全量归属

| # | 新类（落点包） | 方法（个数） | 注入依赖 | 随组迁移的私有元素 | 对应 handler |
|---|---|---|---|---|---|
| 1 | `BattleEntryMessageService`（`battle/entry/`） | `handleAskEnterBattle`(1) | `battleEntryAppService` | `EnterBattleResult` 归属见 D3 | `AskEnterBattleMessageHandler` |
| 2 | `BattlePlayerStateMessageService`（`battle/service/`） | `handleSelectCharacter`、`handleTrySelectHero`、`handleSelectHero`、`handleSelectRunePage`、`handleLoadBattleComplete`、`handleReportAltarStrawSolder`、`handleGuideStepComp`、`handlePlayerDisconnect`、`handleQuickBattleEnd`(9) | `battleService`、`battleSession` | `resolveHeroCamp`、`LOGGER` | 9 个（含引导战特化，见 D5） |
| 3 | `BattleMovementMessageService`（`battle/move/`） | `handlePlayerMove`、`handleMoveToPosition`、`handleStopMove`(3) | `battleService`、`battleSession` | `resolveBattleSession`、`DEFAULT_MOVE_SPEED` | 3 个 |
| 4 | `BattleGoodsMessageService`（`battle/goods/`） | `handleBuyGoods`、`handleUseGoods`、`handleSellGoods`、`handleMoveGoods`(4) | `battleGoodsService`、`battleCombatAppService`（`handleUseGoods` 传 `attack` 方法引用） | — | 4 个 |
| 5 | `BattleRecoveryMessageService`（`battle/recovery/`） | `handleBuyRebornHero`(1) | `battleRecoveryAppService`、`battleSession` | `sendFreeStateSnapshotNow` 回调 | 1 个 |
| 6 | `BattleSpecialActionMessageService`（`battle/action/`） | `handleAbsorbMonster`、`handleGasExplosion`(2) | `battleSpecialActionAppService` | — | 2 个 |
| 7 | `BattleCombatMessageService`（`battle/combat/`） | `handlePlayerAttack`、`handleLockTarget`(2) | `battleCombatAppService` | — | 2 个 |

合计 22 个方法。25 个 handler 映射到 22 个方法（部分方法被多个 handler 复用，如
`handleGuideStepComp`、`handlePlayerAttack`），实施批次按文件逐一核对，SHALL NOT 漏改。

### D2 · 落点、命名与注解

- 命名 `BattleXxxMessageService`，落在既有能力域包，与同包 `*AppService` / `*Service` 同构，
  符合规则 §4 的「非 tick 业务服务」落点，不新建 `battle/message/` 之类新包。
- 每个类 `implements InBattleService`（P0-1 定稿的空标记，无需实现方法）、
  `@BattleScope`、`@Inject` 构造器；需要本场 `BattleSession` 的组显式注入，不引入静态反查。
- 字段 `LOGGER` 按 `Java代码格式规范.md` 规则 19 命名；注释中文、日志英文规则不变。
- 参数校验逻辑随方法整体迁移，语义逐字保持不变（不改战斗语义 / 协议 / 数值 / C++ 对齐结论）。

### D3 · 共享元素归属

- **`EnterBattleResult`**：现为 `VirtualThreadBattleMessageHandler.EnterBattleResult`（590 行，
  `public static`，11 个访问器，持有 `GSToGC` protobuf 字段）。被
  `BattleEntryAppService:44/49/50`、3 个定向测试、`BattleMessageHandlerDispatchTest:19`
  以限定名引用。定稿：提到顶层 `battle/model/EnterBattleResult`（纯数据载体，
  `implements InBattlePojo`），上述引用全部改为新类；该迁移在**批 6（入场组）**完成，
  其余批次不得提前移动，避免跨批编译中断。
- **私有辅助方法**：`resolveBattleSession` → 批 5（移动组）；`sendFreeStateSnapshotNow`
  → 批 4（回生组，作为 `buyRebornHero` 的方法引用参数）；`resolveHeroCamp` → 批 2（玩家状态组，
  `handleQuickBattleEnd` 用）。三者在各自批次内迁为 private，SHALL NOT 跨组共享。
- **`DEFAULT_MOVE_SPEED`**（720.0，含 C++ 对齐 Javadoc）→ 批 5 随移动组迁移；
  实施前核实 `BattleMovementAppService` 是否已有等价常量，若有则复用并保留 C++ 行号引用。
- **`battlePhaseAppService`**：22 个方法体无直接调用，批 2 实施时全量 grep 核实，
  确认零调用后从新 service 构造器中移除（不迁移无用依赖）。

### D4 · `VirtualThreadBattleMessageHandler` 去留：全部迁出后删除

不留空 facade / 空壳类（符合「不留死代码」原则）。收尾批（批 8）执行：
- 删除该类文件；
- `BattleLayerContractTest.SERVICE_CLASSES` 移除该项，`upperLayersDoNotBypassServiceBoundary`
  对 `VirtualThreadBattleMessageHandler.class` 的字段断言改为对 7 个新 service 的等效检查或删除；
- 全库 grep 确认零残留引用（含 Dagger 生成的 `_Factory` 由编译期重新生成，产物不入库）。

### D5 · handler 改动

25 个 `*MessageHandler` 的构造器参数类型与字段由 `VirtualThreadBattleMessageHandler` 改为 D1
对应的新 service，`handle(...)` 内的单行委托调用点保持不变（方法名 / 参数不变）。
`GuideStepCompGuideMessageHandler`（引导战差异化，带 DEBUG 日志）归入批 2，
实施时复核其差异化语义不被注入类型切换影响。

### D6 · Dagger / Spring 装配

- 7 个新 `@BattleScope` service 由 `BattleComponent` 子组件编译期自动提供，Dagger 生成各自
  `_Factory`；`SpringBridgeModule` 的 8 个进程级 bean 绑定不变（A2：单例仍由 Spring 持有）。
- `BattleMessageRoutingModule` / `GuideBattleMessageRoutingModule` 的
  `@Binds @IntoMap @IntKey` 不变（handler 类名不变，只改其构造依赖类型）。
- **每批首个动作** SHALL 跑 `mvn -pl scene-server -am clean compile -DskipTests` 验证
  Dagger 注解处理与装配完整性；编译期报错即该批不成立，SHALL NOT 带病继续。

### D7 · P1-4 门禁连带

每批新建的 service SHALL 同步加入 `BattleLayerContractTest.SERVICE_CLASSES`（ASCII 升序，
`spotless:apply` 归位）；`everyContractImplementorIsRegistered` 会把漏登记的新类直接报出来。
批 8 删除 facade 时同步移除其清单项。四层契约接口、契约测试其余断言、`D1_ALLOWED_METHODS` /
`VALUE_OBJECT_PRIMITIVES` 零改动。

### D8 · 测试影响清单

| 范围 | 文件 | 处置 |
|---|---|---|
| 8 个定向测试类（约 32 `@Test`） | `VirtualThreadBattleMessageHandler*Test` | 按组改注入字段与调用目标；逐批跑对应定向测试 |
| 分发表 | `BattleMessageHandlerDispatchTest`（24 处调用） | 按 handler 所属组改 mock / 注入；批 8 全量复核 |
| 其余引用 | `BattleGuideEventServiceTest`(3)、`BattleSessionGuideSpecializationTest`(2)、`GameUnitMoveBoundaryTest`、`BattleEntryAppService` | 仅触及 `EnterBattleResult` 与同名 `handleGuideStepComp` 的引用，按 D3/D5 核对 |

测试 SHALL 只改注入类型 / 限定名引用，SHALL NOT 放宽断言或删用例。

### D9 · 分批计划（7 个能力域批 + 1 个收尾批）

顺序按「依赖少、可独立验证」优先，道具组作试点（测试覆盖最集中，能最早验证全链路）：

| 批次 | 范围 | 关键风险点 |
|---|---|---|
| 批 1 | 道具组（4 方法 / 4 handler） | `handleUseGoods` 的 `battleCombatAppService::attack` 方法引用；`GoodsAbsorbTest` 19 处 |
| 批 2 | 战斗组（2 / 2） | `handlePlayerAttack` 多 handler 复用 |
| 批 3 | 特殊行为组（2 / 2） | — |
| 批 4 | 回生组（1 / 1） | `sendFreeStateSnapshotNow` 方法引用回调 |
| 批 5 | 移动组（3 / 3） | `resolveBattleSession`、`DEFAULT_MOVE_SPEED`、C++ 行号注释 |
| 批 6 | 入场组（1 / 1） | `EnterBattleResult` 顶层迁移 + `BattleEntryAppService` 与测试的限定名引用 |
| 批 7 | 玩家状态组（9，最大） | `handleQuickBattleEnd` 的 `submitCommand`、引导战特化 handler |
| 批 8 | 收尾 | 删除 facade、门禁清单清理、全库残留归零、全量回归、同步主 spec、归档 |

每批固定动作：新建 service → 改对应 handler → `SERVICE_CLASSES` 登记 → 改对应测试 →
D6 编译验证 → 定向 + 模块全量 + 全模块回归 → `spotless:check` / `checkstyle:check` /
`git diff --check` / `openspec validate` → 单独本地 commit（不 push）。
**change 全程保持活动**，直到批 8 才同步主 spec 并归档。相邻小组可由用户按轮次合并，
但每批 SHALL 独立回归、单独 commit。

### D10 · 行尾 / 格式

新增 Java 文件按 `源码与配置文件编码规则.md` / `Java代码格式规范.md`：UTF-8 无 BOM、
工作区纯 CRLF（`core.autocrlf=true`）、LF 提交、行宽 120、4 空格、K&R、import 三组分组、
Javadoc 中文紧贴元素。批量插入前 SHALL 实测目标文件行尾（既有 md 行尾不统一，
详见 `feedback_doc_sync_eol` 同类教训）。

## Risks / Trade-offs

- **[7 个新类是否过碎]** → 按委托目标分组是实测出的最小内聚边界；每个新 service 只依赖
  1-3 个 AppService，SRP 收益明确。若用户后续认为过碎，可在批 8 前合并相邻小组，
  但合并 SHALL 保持「一组一委托目标」原则。
- **[删除 facade 是否影响 Dagger 路由表]** → `@Binds` 绑定的是 25 个 handler 类，不是 facade；
  handler 类名不变，仅构造依赖类型变化，D6 编译验证兜底。
- **[`EnterBattleResult` 迁移跨批编译]** → 定在批 6 一次性完成，其余批次保留原限定名，
  避免中途编译中断。
- **[25 handler / 22 方法非一一对应]** → D5 要求逐文件核对，SHALL NOT 按数量想当然映射。
- **[本轮是否偏保守]** → design 原始定稿即「拆分留后续 change 以降低回归风险」；
  93 处调用点 + Dagger 编译期装配 + 34 个定向测试，先定稿再逐批实施风险最低。

## Migration Plan

1. 本轮：建四个 artifacts，定稿方案（D1-D10），跑 `openspec validate`，本地 commit，
   **change 保持活动**。
2. 后续轮次：按 D9 批 1 → 批 8 逐批实施，每批独立回归 + 单独本地 commit。
3. 批 8 收尾：删除 facade、门禁清理、全库残留归零、全量回归、同步主 spec、归档。
4. 归档说明注明「纯 Java 重构、无 C++ 语义变更，不适用 SceneServerAnalysis 回写」。

不做灰度；每批为纯代码迁移，可用本地 `git revert` 回滚单批。

## Open Questions

无。逐方法归属、落点、共享元素、装配 / 测试 / 门禁影响、分批顺序均已实测定稿。
以下三项为**实施期核实点**（不阻塞方案定稿，已写入对应批次 tasks）：
① `DEFAULT_MOVE_SPEED` 在 `BattleMovementAppService` 是否已有等价常量；
② `battlePhaseAppService` 是否确为零调用可移除；
③ 25 个 handler 到 22 个方法的复用映射逐文件核对。

## Architecture Principles Compliance

逐条对照 `openspec/architecture-principles.md`（items 1-16）：

| # | 检查项 | 判定 |
|---|---|---|
| 1 | SRP | **触及并满足**：按 7 个委托目标能力域拆分，消除单一类依赖全部 8 个 AppService |
| 2 | OCP | 满足：handler 依赖具体 service 类型不变，扩展新能力域只需加新 service + 改对应 handler |
| 3 | LSP | 不涉及：无继承关系变化 |
| 4 | DIP | 满足：service 仍依赖 AppService 抽象，handler 经构造注入，不反向取容器 |
| 5 | ISP | 满足：每个新 service 只依赖自己需要的 1-3 个 AppService，不强迫依赖全部 |
| 6 | LoD | 满足：`resolveBattleSession` 等辅助随组私有化，不跨组共享 |
| 7 | CARP | 不涉及：无组合关系变化 |
| 8 (A1) | `BattleSession` 只做门禁与 facade | 满足：拆分不动 `BattleSession`；新 service 注入本场 `BattleSession` 但不扩大其职责 |
| 9 (A2) | 进程级单例只由 Spring 持有 | 满足：8 个 AppService 仍经 `SpringBridgeModule` 注入，7 个新 service 为 `@BattleScope` 战斗级 |
| 10 (A3) | 异步走 VirtualExecutors | 不涉及：不新建虚拟线程；`submitCommand` 语义保持不变 |
| 11 (A4) | Nacos 唯一服务发现 | 不涉及 |
| 12 (A5) | 路由按 `(namespace, msgId)` 唯一归属 | 满足：`@IntKey` 4 张表与 handler 类名不变 |
| 13 (A6) | 完整复刻 C++ 语义、不留死代码 | 满足：方法体逐字迁移、C++ 行号引用随 `DEFAULT_MOVE_SPEED` 保留；facade 删除不留空壳 |
| 14 (A7) | 对外 GUID 与内部索引分离 | 不涉及 |
| 15 (A8) | 线格式冻结 | 满足：25 个 handler 的 protobuf 解析与委托参数不变 |
| 16 (A9) | 外部源码只读 | 遵守：未读改 `cpp_lastwar` / `unity_lastwar` |

补充：不引入进程级全局反查表；P0-1 的空标记契约与 P1-4 的全库扫描门禁均繼續生效。
