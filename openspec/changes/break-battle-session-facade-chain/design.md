# Design（v3 · 2026-12-04 二次证伪后收缩为声明层断链）

> 本版取代 v2 / v1。用户 2026-12-04 裁定「A：收缩目标连续做完声明层断链」。
> v1 L1（2-getter 收窄）与 v2 L2~L5（5 个 GAP 承载者逐字迁移 → 删契约壳）均经全库实测证伪；
> 本版据实把目标收缩为**声明层 / 注入源层断链**，并把「方法体瘦身不可达」作为实证结论留档。
> 目标不变的部分：`BattleSession` 不再是能力接口的实现者与注入源、删万能门面、删冗余聚合层、
> 编译期 DAG 零环、行为逐字不变。

## Context

### 立项依据与批次 0

- 立项：`docs/topics/38-BattleSession断链重构实测报告.md`。原始目标态：`BattleSession` 只承接
  DI 对象图根 + 生命周期 + 线程边界 + 装配，不再作为 209 方法的万能能力出口。
- 批次 0（commit `7a229320`）：change 四件套 + 报告规范化 + 基线验证（全量 `mvn test` /
  `check_all.py` 12 步 ALL PASSED），0 行 Java 改动。
- 方案订正（commit `0e7cbe98`）：v2「能力源换宿主」。
- 用户裁定：连续执行模式，一次做到底、不中途打断、仅本地 commit、不 push。

### 一次证伪（v1 L1）

报告称 `BattleOutboundGateway` 为 16 方法且可用「只包装两个 raw outbound」的纯承载者替换；
实测为 20 方法（2 getter + 18 高层 send/notify），`BattleNotifyGatewayImpl` 的 38 方法全部委托
`sightSystem` / `notifyService` / `actionStateSyncSystem` / `skillStateSyncSystem` /
`unitEventBridgeService`（晚构造），`SightNotifyService` / `BattleNotifyService` / `BattleSpawnSystem`
重依赖高层方法。按 v1 tasks 1.3 动手第一处即编译失败。v2 已订正。

### 二次证伪（v2 L2~L5，本版核心，L1 前置实测）

v2 假设「`BattleSession` 的契约方法都是失去调用点即可删的薄委托壳，可逐字迁入 5 个 GAP 具名承载者」。
逐字核对 `BattleSession.java` 全文 / `BattleAssembler.java` 装配顺序 / 5 个 GAP 接口 /
`GuideBattleSession.java` / `SkillEffect.bindBattleContext` 后证伪：

| 证据 | 位置 | 结论 |
|---|---|---|
| 门面是刻意的语义中介 | `BattleResidualCapabilityFacade.java:39-42` | 注释明写「逐字委托回该视图，**保持门禁、覆写与自调用重载语义不变**」 |
| 效果链入口把根对象自身当窄接口注入 | `BattleSession.java:2050`、`:2064` | 门禁 + `effect.bindBattleContext(this, this, this, this, this)`，去掉 `implements` 即编译失败 |
| 效果链自调用与反射覆写检测 | `BattleSession.java:2072-2170` | `addEffectsFromCfg` / `addEffectsFromNextCfgs` 系列自调用重载 + `isAddEffectsFromCfg4ArgsOverridden()` 用 `getClass()` 反射检测子类覆写 |
| 子类多态 | `BattleSession.java:656` / `GuideBattleSession.java:29` | `supportsGuideBattleSpecialization()` 基类 false、子类 true，迁移即失效 |
| 真实实现 / 传 this / 带门禁 | `BattleSession.java:454`、`:1465-1466`、`:1524`、`:1655`、`:1912` | `requestBattleFinish` 真实实现、`autoRebornHero(this,...)`、`updateHeroPos` / `registerUnit` / `enableGuideBornSoldierByStep` 经 `gateHelper` 门禁 |
| 构造顺序环 | `BattleAssembler.java:207-247` vs `:174` | B 类方法依赖 `gateHelper`（根对象私有）与 `effectChainFacade` / `spawnSystem` / `heroAiQueryService` / `worldLifecycleService`（晚构造），而 GAP 承载者必须早构造才能当这些 service 的注入源 |
| 单字段句柄锁定 | `GameUnit.java:35`、`GameUnitUtils.java:605-676` | 12 个 typed getter 要求一个实现全部 14 窄接口的对象（D7） |
| 具体类型直接调用 | `BattleService` / `BattleMessageRouter` / 各 Command / `GuideBattleSession` / 单测 | 删契约方法即编译失败 |

**决定性结论**：`BattleSession` 的 209 个方法不是「无调用点的薄委托壳」，而是被
「单字段句柄 + 线程门禁 + 子类多态 + `bindBattleContext(this)` + 具体类型调用」共同锁定的
**业务入口**。在「行为逐字不变」约束下，把它们迁到独立承载者或删除，在本 change 范围内不可达；
真正瘦身须改 `GameUnit` / `Hero` / `NPC` 对象图并迁移门禁/覆写机制，正是归档 change
`2026-12-03-shrink-battle-session-facade` D7 划到「另一个大工程，SHALL NOT 顺手做」的范围。

### 唯一行为等价的可达路径

新建一个**早构造、只依赖 `session`、实现全部 15 个窄接口、但逐字委托回 `BattleSession`**
的 `BattleUnitCapabilitySource`，替代 `BattleResidualCapabilityFacade` 的能力源角色：

- 它与门面同构（唯一字段 = 根对象、早构造、运行期经 `attachServices` 拿晚构造 service），
  因此**天然打破构造环**，无需 38 方法解环句柄、无需 5 个 GAP 承载者、无需改 8063 调用点声明。
- 所有方法终点仍是 `session.xxx()`，门禁 / 覆写 / 自调用 / 传 this / 广播时机逐字不变。
- `BattleSession` 去掉 `implements BattleContextView`、删冗余聚合层、不再是任何注入源。

## Goals / Non-Goals

**Goals**

- `BattleSession` 去掉 `implements BattleContextView`，**声明层脱身**；不再是任何能力接口的
  实现者与注入源（A1 白名单用途：生命周期 / GATE / 装配 / 多态除外）。
- 删 `BattleResidualCapabilityFacade`（99 委托）与 `BattleContextView`（冗余聚合层）。
- 装配层 24 处 facade 注入点 + 窄接口 session 实参统一换为 `BattleUnitCapabilitySource`；
  单位单字段句柄注入源由 `session` 换为 `BattleUnitCapabilitySource`。
- 编译期 DAG 零环、行为逐字不变、全量用例 + `check_all.py` 12 步逐批全绿。
- 「方法体瘦身不可达」作为实证结论写入本 design 与归档说明，供后续 change 复用。

**Non-Goals（v3 明确交付边界）**

- **不删 `BattleSession` 的 209 个方法**：方法数 / 有效行不减是本版合法终态，不是遗漏。
- 不物理删除 `BattleUnitContext`（单字段句柄模型需要，D7），但重新定位为单位能力源句柄接口。
- 不改 8063 个窄接口调用点的类型声明；不新建 `BattleNotifyGatewayHandle` / 5 个 GAP 承载者。
- 不改 C++ 对齐语义 / 协议字段 / 线格式 / 战斗数值 / 线程模型 / 门禁与子类覆写语义。
- 不引入 Spring 注解 / 容器反查 / `getInstance()` / 裸虚拟线程 / lambda / 匿名类 / 任何 `switch` /
  锁 / 并发容器 / volatile / Atomic*。
- 不执行 `git push`。

## Decisions

### D1 · v3 分层（4 批，取代 v2 五层）

1. **L1 承载者**：新建 `BattleUnitCapabilitySource`（`battle/world/`，`implements BattleUnitContext,
   BattleGuideAccess, InBattleService`），唯一字段 `final BattleSession session`，15 窄接口全部
   方法逐字委托回 session；早构造（`BattleAssembler.java:174` 位置）。契约取 `InBattleService` 而非
   `InBattleController`：`BattleLayerContractTest.upperLayersDoNotBypassServiceBoundary`（:305-311）禁止
   controller 层类持有 `BattleSession` 字段，L1 实测 RED 后按判据订正，12 步门禁全绿。
2. **L2 换注入源**：`BattleAssembler` 把 24 处 `residualFacade` 与窄接口 `session` 能力源实参替换为
   `unitCapabilitySource`；`unitFactory` 注入源换为 capabilitySource；`BattleSession.addEffect` 的
   `bindBattleContext(this,...)` 改传 capabilitySource（经 `attachServices` 注入）。**此批 `BattleSession`
   仍保留 `implements`，保证逐批可编译**。
3. **L3 脱身 + 删门面**：`BattleSession` 去掉 `implements BattleContextView` 与全部冗余 `@Override`；
   删 `BattleContextView.java` / `BattleResidualCapabilityFacade.java`；清理生产与测试 import / 测试桩。
4. **L4 源码锁演进 + L5 验证归档**：15 个源码锁改锁终态并真红；全量 `mvn test` + `check_all.py`
   12 步 + `openspec validate --changes`；勾齐 tasks、同步主 spec、归档。

### D2 · capabilitySource 委托回 session 是唯一行为等价路径

不把 209 方法平移到另一个万能类（v2 D5 仍成立），也不新造 5 个承载者。capabilitySource
**自身无业务实现体**，方法体全部是 `session.xxx()` 单行委托；它承担的是「对外发布能力」这一
独立职责（SRP），`BattleSession` 承担「根 / 生命周期 / 门禁 / 编排」。行为等价性：
`消费点.capabilitySource.xxx()` → `session.xxx()`，与换源前 `消费点.residualFacade.xxx()` →
`session.xxx()` 终点相同、参数相同、线程归属相同，仅去掉一层间接。

### D3 · 构造环解法

`BattleNotifyGatewayImpl`（`:254`）/ `partialGateway`（`:262`）/ `messageGateway`（`:252`）晚构造，
而 `SightNotifyService` 等在 `SightSystem` 构造期（`:210`）就需要出站能力。capabilitySource 与
原门面同构：最早构造、只依赖 `session`（构造参数已存在）、运行期由 `session.attachServices(this)`
（`:205` / `:265`）解引用晚构造 service。**零中介在编译期 DAG 下不可达**，但中介从「万能门面」
收敛为「单一能力发布者」，且 `BattleSession` 不再是注入源。

### D4 · 单位侧保留单字段句柄，换实现者

`GameUnit.battleSession: BattleUnitContext` 由 `BattleUnitCapabilitySource` 提供，`GameUnitUtils`
12 个 typed getter 零改动；`Hero` / `NPC` / `BattleNpc` 构造参数类型逐字不变。

### D5 · bindBattleContext 换源

`SkillEffect.bindBattleContext` 首参保存为 `effectChain`（`SkillEffect.java:158-161`），`FlyEffect`
覆写保存另外 4 项。换源后 5 个参数由 `capabilitySource` 提供，最终仍委托回 `session`，
`resolveEffectChain()` / 效果子类的战斗表现逐字不变。`BattleSession` 经 `attachServices` 持有
capabilitySource 字段，不引入新的静态反查。

### D6 · 实证结论：方法体瘦身不可达（留档）

见 Context「二次证伪」表。本 change 不尝试删除契约方法、不迁移门禁/覆写机制、不改 `GameUnit`
对象图；`BattleSession` 方法数不减是**据实收缩后的合法终态**，SHALL NOT 记为「未完成」。
后续若要真正瘦身，须另开 change 处理单字段句柄拆分与门禁迁移，并接受行为等价性风险。

### D7 · BattleUnitContext 保留并重新定位

`BattleUnitContext.java:13-17` 从「`BattleSession` 实现的聚合契约」变为「单位能力源句柄接口」，
由 capabilitySource 实现；`BattleContextView.java:12` 作为冗余聚合层被删除。

### D8 · 源码锁真红纪律

每批改装配前注入旧写法使锁 FAIL（RED=1），完成后 GREEN=0；不降低断言强度。

## Architecture Principles Compliance

逐条对照 `openspec/architecture-principles.md` 检查清单 1~20；v1 表未触及项仍成立，本版更新触及项：

| # | 检查项 | 如何满足 |
|---|---|---|
| 1 | SRP | `BattleSession` 只做根 / 生命周期 / 门禁 / 装配；capabilitySource 只做能力发布（自身无实现体）。 |
| 3 | LSP | `GuideBattleSession` 覆写保留在 `BattleSession`；capabilitySource 委托回运行时的 session 实例，多态语义不变。 |
| 4 | DIP | 消费点静态声明仍是窄接口，注入源为独立承载者，不依赖 `BattleSession` 具体类型。 |
| 5 | ISP | 删 `BattleContextView`；保留 `BattleUnitContext` 作为单字段句柄（D7）；不新增万能接口。 |
| 8 | A1 BattleSession 边界 | 只去掉 `implements` 与冗余 `@Override`、改 `bindBattleContext` 注入源；门禁 / 装配 / 薄转发不变，不删业务实现体。 |
| 9 | A2 编译期 DI 单一入口 | capabilitySource 由 `BattleAssembler` 手工装配（既有先例）；无 Spring / `getInstance()` / 容器反查。 |
| 13 | A6 完整复刻、无死代码 | 纯结构重构，不涉 C++ 语义；不借「删死代码」减行。 |
| 17 | A10 一文件一主体 / 无语法糖 | 新承载者一个 `.java` 一个顶层类型，无嵌套 / 匿名类 / lambda / 方法引用 / 任何 `switch`。 |
| 18 | A10 P1/P5/P6 | 删 `implements` / 接口 / 类是结构变更：本次为**停服更新**语义（非 patch 发布）。 |
| 19 | A10 J1~J4 | 新承载者恰好一个 `InBattle*` 契约、无静态常量混入、无无序列化语义 `transient`；`check_layer_hygiene.py` 验证。 |
| 20 | 规模 ≤2000/200 | capabilitySource 约 200 个单行委托方法，有效行须 <2000；`BattleSession` 有效行不增（删 `@Override` 略降）；`check_java_size.py --all` 验证，不进 allowlist。 |

其余门禁：线程归属三作用域——capabilitySource 是 in-battle 作用域、owner 为 `BattleActorRuntime`
单虚拟线程，不引入锁 / 并发容器 / volatile / Atomic*（唯一字段是构造期一次写入、运行期只读的普通引用）；
DI 契约覆盖——新承载者恰好实现一个 `InBattle*` 契约；docs——报告文件已规范化。

## Risks / Trade-offs

- **[交付边界]** `BattleSession` 方法数不减，原始报告「不再是 209 方法万能出口」只达成
  「声明层 / 注入源层」，未达成「方法数量瘦身」。已由用户裁定 A 接受，并写入 D6 留档。
- **[新承载者规模]** capabilitySource 是 ~200 方法的委托类，形态接近万能门面；区别是它不持有
  根对象以外的状态、自身无业务实现、职责单一（能力发布），且替换掉了原来的 99 委托门面 +
  `BattleContextView` 两层结构。
- **[环风险]** D3 顺序不可换；每批 `mvn -pl scene-server -am clean compile -DskipTests` 验证 DAG。
- **[编译耦合]** L2（换源）与 L3（去 `implements`）可分开编译：L2 时保留 `implements`，
  L3 再去声明，保证每批独立可编译、可回滚。
- **[测试桩]** 15 个源码锁中的 `BattleContextView` / 门面引用须在 L4 同步演进，删类前必须完成。
- **[CRLF/编码]** 既有 Java 文件纯 CRLF → 改动前用 Python 实测行尾按原行尾构造；新文件 UTF-8 无 BOM + LF。

## Migration Plan

1. L1~L5 逐批：实测 → 建承载者 / 换源 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
   `python scripts/ci/check_all.py`（12 步）→ 本地 commit（不 push）。
2. 每批独立可回滚；任一环节 RED 即停在该批。
3. 全部完成、`openspec validate --changes` 通过后再同步主 spec 并归档。
4. 部署为停服更新（结构变更，非 patch 热更）。

## 批次执行记录（2026-12-04 实测）

### 实施期合并与据实订正

- **L1 单独落地**（commit `f59df6fe`）：新建 `BattleUnitCapabilitySource`，从 16 个窄接口提取
  213 个方法（去重）逐字委托回 `BattleSession`；契约取 `InBattleService` 而非 `InBattleController`
  ——`BattleLayerContractTest.upperLayersDoNotBypassServiceBoundary`（:305-311）禁止 controller 层类
  持有 `BattleSession` 字段，L1 实测 RED 后按判据订正，12 步门禁全绿。
- **L2 / L3 / L4 合并为一次实施**：三者因源码锁与编译强耦合，无法各自全绿。换注入源
  （`BattleAssembler` 37 处 `residualFacade` + 9 处 `session` 能力源实参、运行期
  `BattleCombatAppService` / `BattleSessionRuntimeFactory` 5 处调用点）、去 `implements`
  （删 105 个冗余 `@Override`）、删 `BattleContextView` / `BattleResidualCapabilityFacade`、
  清理 javadoc 引用。
- **测试影响面实测远超规划**：去掉 `implements` 后，24+ 个测试文件、100+ 处把 `BattleSession`
  实例当窄接口实参，需逐处换为 `new BattleUnitCapabilitySource(session)`（对 mock 委托回 mock，
  原 stub 全生效）。这是声明层断链的固有成本；v3 Context 原先只登记 15 个源码锁，据实订正。
- **8 个源码锁演进为 v3 终态**（真红：回添 `implements` / 门面 / 旧装配即失败），删除门面专属
  `BattleResidualFacadeDelegationOnlyTest`；`BattleWorldLifecycleServiceTest` 2 处行为断言改为
  验证单位句柄委托回 session。`BattleFacadeBehaviorParityTest` 8 个 Error 是批量替换造成
  `Map.ofEntries` 重复 key 的类初始化失败，非行为回归，已修并改为 v3 终态断言。
- **方法数实测**：`BattleSession` public 方法 293 → 294，新增 1 个 `getCapabilitySource()`
  接线 getter（运行期调用点与测试需经它取能力源），契约方法一个未删，符合 D6 边界。
- **checkstyle**：替换产生 271 处长行违规，用「只在顶层参数逗号 / 方法链 / `new Xxx(` 处折行、
  避开字符串与泛型」的安全折行器清零，折后重跑全量测试确认语法与行为未变。

### 验证证据

- `mvn -pl scene-server -am test`：1282 用例 + common 152 全绿，BUILD SUCCESS。
- `python scripts/ci/check_all.py`：12 步 ALL CHECKS PASSED（含 checkstyle、热更形态、
  DI 契约覆盖、layer hygiene、java size、docs、线程归属）。
- `openspec validate --changes` 通过。
- 实证复核：生产代码 `BattleContextView` / `BattleResidualCapabilityFacade` 零命中；
  `BattleSession implements` 为空；`unitCapabilitySource` 有生产构造点（`BattleAssembler.java:174`）。
- 纯 Java 结构重构，不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步服务器知识库。

## Open Questions

无。两次证伪已按实测裁决；交付边界由用户裁定 A 固定。
