# Design（v2 · 2026-12-04 二次实测订正）

> 本版取代 v1。v1 的 L1 方案（把出站消费点统一收窄为 2-getter 接口）经二次全库实测证伪，
> 按 v1 `tasks.md` 1.3 动手第一处即编译失败。用户 2026-12-04 裁定「订正方案后连续做完」。
> 本版据实重写分层，目标不变：`BattleSession` 脱身、删万能门面、行为逐字不变、编译期 DAG 无环。

## Context

### 立项依据与批次 0

- 立项：`docs/topics/38-BattleSession断链重构实测报告.md`。目标态（用户裁定）：`BattleSession` 只承接
  DI 对象图根 + 生命周期 + 线程边界 + 装配，不再作为 209 方法的万能能力出口。
- 批次 0（commit `7a229320`）：change 四件套 + 报告规范化 + 基线验证（全量 `mvn test` 8 模块
  BUILD SUCCESS / `check_all.py` 12 步 ALL PASSED），未改任何 Java 源码。
- 用户裁定：连续执行模式，一次做到底、不中途打断、仅本地 commit、不 push；报告文件规范化纳入 docs 体系。

### 二次实测订正：原 L1 方案证伪（本版核心）

| 项 | v1 假设（报告 / tasks 1.3 / design D2） | 二次实测结论 |
|---|---|---|
| `BattleOutboundGateway` | 16 方法，2 raw outbound 即可纯实现 | **20 方法**（`BattleOutboundGateway.java:20-61`）：2 getter + 18 高层 send/notify |
| 出站消费点 | 5 个消费点只用 2 getter，可统一收窄 | 仅 `SightSystem` / `BattleReconnectSnapshotService` / `SkillStateSyncSystem` / `MovementSyncSystem` 是 getter + 底层 broadcast；`SightNotifyService`（20+ 处 `sendMsgToWatchers` / 快照 / `sendMsgToWatchersByType`）、`BattleNotifyService`（24+ 处 `sendMsgToAllWatcher`）、`BattleSpawnSystem`（3 处 notify）、各 effect/skill 均重依赖**高层方法** |
| 高层方法实现位置 | 纯底层出口可实现 | `BattleNotifyGatewayImpl.java:88-274` 的 38 方法全委托 `sightSystem` / `notifyService` / `actionStateSyncSystem` / `skillStateSyncSystem` / `unitEventBridgeService`；它在 `BattleAssembler.java:254` 才构造（依赖 210 行 `sightSystem`、231 行 `notifyService`） |
| 门面角色 | 可机械替换的万能适配器 | `BattleResidualCapabilityFacade.java:39-42` 注明是「阶段 C 4.0 批 1（design D23 方案 A）」刻意引入的**解环中介**：最早构造（`BattleAssembler.java:174`）、只依赖 `session`，运行期经 `BattleSession.attachServices`（`:334`）拿到晚构造的 `notifyGateway`。`SightNotifyService` 由 `SightSystem` 构造期 `new`（`SightNotifyService.java:42`），此刻 3 个快照 service 尚未构造，能力**只能**经此中介延迟解引用 |

**归档佐证**：`openspec/changes/archive/2026-12-03-shrink-battle-session-facade/design.md` 的 D3/D5/D7
反复记录「188 个聚合契约方法被锁定不可删」；D7 `:339-341` 明写「真正的接口删除需改
GameUnit/Hero/NPC 的对象图（GameUnitUtils 把 `unit.getBattleSession()` 当能力接口用），属另一个大工程」；
B4 把 facade 注入点从 37 强化到 38。

**结论**：零中介在编译期 DAG 下不可达。必须保留**一个**「更窄的解环承载者」，但它只覆盖出站/通知
能力域、委托到具名承载者 `BattleNotifyGatewayImpl`、不委托回根对象——这是 `BattleSession` 能脱身的关键。

### 关键架构事实：8063 调用点 ≠ 8063 处改动

归档 design `:24-38`：前一 change `decouple-battle-context-implementations` 已把主要消费点的**静态声明**
收窄为能力域窄接口，只是运行时注入实例仍是 `BattleSession`。因此断链的核心动作是**换注入源**，不是改
8063 个调用点的类型声明。实测 `BattleAssembler` 里 `residualFacade` 24 处、`session` 18 处，对应构造参数
**全部是窄接口**（见下表），改成具名承载者实例即可，不改任何消费点源码。

### 聚合契约引用面实测（生产极小 / 测试集中）

- 生产：12 文件约 30 处。`BattleUnitContext` 被 `GameUnit`(`GameUnit.java:35`) / `Hero`(`:163`) /
  `NPC`(`:75`) / `BattleNpc`(`:12`) / `BattleUnitFactory`(`:22`) 持有；`BattleContextView` 仅
  `BattleSession`(`:116`) / `BattleResidualCapabilityFacade`(`:39,49`) 引用；`UnitRegistry` /
  `BattleCombatAccess` / `BattleMovementAccess` 仅 javadoc 引用。
- 测试：15 个源码锁约 120 处（`RuntimeObjectContextNarrowingTest` 37、`ContractTerminalStateTest` 13、
  `BattleUnitEventBridgeServiceTest` 16、`ConsumerSiteNarrowingTest` 11 等）。
- `GameUnitUtils.java:605-676` 有 12 个 typed getter（`getMovementAccess` / `getCombatAccess` /
  `getUnitLookup` / `getMessageGateway` / `getPlayerIntent` / `getConfigLookup` / `getRobotSkillMemory` /
  `getEffectChain` / `getLifecycle` / `getNotifyGateway` / `getOutbound` 等），全部把
  `unit.getBattleSession()`（单字段 `BattleUnitContext`）转为窄接口。**单字段句柄模型要求必须有一个实现
  全部 14 窄接口的对象**——这是 `BattleUnitContext` 不能物理删除、只能「换实现者」的架构原因（订正点 D7）。

### 现有具名承载者清单（11 个已存在 / 5 个 GAP）

| 窄接口 | 具名承载者 | 状态 |
|---|---|---|
| `BattleConfigLookup` | `BattleConfigLookupImpl` | 已存在 |
| `BattleIdentityAccess` | `BattleIdentityAccessImpl` / `BattleLookupGatewayImpl` | 已存在 |
| `BattleUnitLookup` / `BattlePlayerLookup` | `BattleLookupGatewayImpl` / `UnitRegistry` / `PlayerRegistry` | 已存在 |
| `BattleRobotSkillMemoryAccess` | `BattleRobotSkillMemoryAccessImpl` / `BattleLookupGatewayImpl` | 已存在 |
| `BattleMessageGateway` | `BattleMessageGatewayImpl` | 已存在 |
| `BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` | `BattleUnitCapabilityGatewayImpl` | 已存在 |
| `BattleNotifyGateway` / `BattleOutboundGateway` | `BattleNotifyGatewayImpl` | 已存在（晚构造，需解环句柄） |
| `BattleEffectChainAccess` | — | **GAP，新建** |
| `BattleUnitSpaceLookup` | — | **GAP，新建** |
| `BattleGuideAccess` | — | **GAP，新建** |
| `BattleLifecycleAccess` | — | **GAP，新建** |
| `BattlePlayerIntentLookup` | — | **GAP，新建** |

### residualFacade / session 注入点参数类型（换注入源不改参数类型）

| 消费点（构造参数） | 期望窄接口 |
|---|---|
| `PassiveSkillManager` | `BattleIdentityAccess` / `BattleConfigLookup` / `BattleEffectChainAccess` / `BattleNotifyGateway` |
| `SightSystem` | `BattleOutboundGateway` / `BattleIdentityAccess` / `BattlePlayerLookup` / `BattleConfigLookup` / `BattleEffectChainAccess` |
| `ActionStateSyncSystem` / `SkillStateSyncSystem` / `MovementSyncSystem` | `BattleNotifyGateway` (+ `BattleUnitSpaceLookup`) |
| `BattleSpawnSystem` | `BattleIdentityAccess` / `BattleConfigLookup` / `BattleUnitSpaceLookup` / `BattleEffectChainAccess` / `BattleOutboundGateway` / `BattleGuideAccess` |
| `BattleSpaceService` / `BattleUnitTickSystem` / `BattleMapNpcManager` / `BattleUnitEventBridgeService` | `BattleUnitSpaceLookup` / `BattleEffectChainAccess` / `BattleGuideAccess` / `BattleNotifyGateway` / `BattleLifecycleAccess` / `BattlePlayerIntentLookup` |
| `BattleNotifyService` / `BattleReconnectSnapshotService` | `BattleOutboundGateway` |
| `BattleGoodsRuleUtils` / `BattleEffectChainService` / `BattleGuideEventService` | `BattleConfigLookup` / `BattleEffectChainAccess` / `BattleUnitSpaceLookup` / `BattleGuideAccess` / `BattlePlayerIntentLookup` |
| `BattleWorldLifecycleService` | `BattleConfigLookup` / `BattleNotifyGateway` / `BattleEffectChainAccess` / `BattleIdentityAccess` |

## Goals / Non-Goals

**Goals**

- `BattleSession` 去掉 `implements BattleContextView`，不再是任何能力接口的注入源；契约方法壳随调用点
  迁出而删除，收敛为 DI 根 + 生命周期 + 34 GATE + 装配 + 少量多态。
- 删 `BattleResidualCapabilityFacade`；删 `BattleContextView`（冗余聚合层）。
- 每个窄接口有且仅有一个具名承载者；装配层按窄接口直接注入具名承载者，行为逐字不变。
- 引入**唯一**且极窄的解环承载者 `BattleNotifyGatewayHandle`（只 `implements BattleNotifyGateway`，
  38 方法转发到 `BattleNotifyGatewayImpl`），替代 `session` 的中介角色；编译期 DAG 零环。
- 全量用例 + `check_all.py` 12 步逐批全绿；仅本地 commit，不 push。

**Non-Goals**

- 不改 C++ 对齐语义 / 协议字段 / 线格式 / 战斗数值 / 线程模型。
- 不改 8063 个窄接口调用点的类型声明（换注入源即可）。
- 不引入 Spring 注解 / 容器反查 / `getInstance()` / 裸虚拟线程 / lambda / 匿名类 / 任何 `switch` /
  锁 / 并发容器 / volatile / Atomic*。
- 不物理删除 `BattleUnitContext`（单字段句柄模型需要，见 D7），但重新定位为「单位能力源句柄接口」，
  由具名承载者实现、不再由 `BattleSession` 实现。
- 不执行 `git push`。

## Decisions

### D1 · 分层顺序（能力源换宿主，取代 v1 五层）

1. **L1 出站解环**：新建 `BattleNotifyGatewayHandle`（早构造，`bind` 装配期一次性注入 delegate）。
2. **L2 补 5 个 GAP 具名承载者**：方法体从 `BattleSession` / facade 逐字迁入，薄委托到已装配 service。
3. **L3 换注入源**：`BattleAssembler` 把 24 处 `residualFacade` + `session` 能力源实参替换为对应窄接口
   具名承载者实例；参数类型逐字不变。
4. **L4 单位侧换源 + 根对象脱身**：新建 `BattleUnitCapabilitySource`（`implements BattleUnitContext`，
   委托到 14 个窄接口承载者）作为单位单字段句柄；`BattleUnitFactory` / 各 service 不再拿到 `session`；
   `BattleSession` 去掉 `implements BattleContextView`。
5. **L5 删门面 + 收敛**：删 `BattleResidualCapabilityFacade` / `BattleContextView` / 绑定它们的源码锁；
   `BattleSession` 删除无调用点的契约方法壳；全库复核 + validate + 同步主 spec + 归档。

### D2 · 解环句柄是唯一中介，且只覆盖出站能力域

`BattleNotifyGatewayHandle implements BattleNotifyGateway, InBattleController`，38 方法全部转发到
`delegate`（`BattleNotifyGatewayImpl`），`bind(delegate)` 在 `BattleAssembler` 装配末尾调用一次。理由：
`BattleNotifyGatewayImpl` 依赖 `sightSystem` / `notifyService` 晚构造，而 `SightNotifyService` 等消费点在
`SightSystem` 构造期就需要出站能力。句柄早构造、运行期解引用，零行为变化（转发目标就是当前
`session → notifyGateway` 链的终点）。句柄**不**实现其它 7 个窄接口、不持有 `BattleSession`、不引入并发原语。

### D3 · GAP 承载者逐字迁移

5 个 GAP 各 1 个 `.java`、1 顶层类型、恰好 1 个 `InBattle*` 契约、满足 J1~J4、in-battle 作用域。
方法体从 `BattleSession` / `BattleResidualCapabilityFacade` 的薄委托壳逐字迁入（参数校验 / 线程门禁 /
单行委托），不改调用顺序与返回值。

### D4 · 单位侧保留单字段句柄，换实现者

`GameUnit.battleSession: BattleUnitContext` 由 `BattleUnitCapabilitySource` 提供（委托到 14 个窄接口
承载者），`GameUnitUtils` 12 个 typed getter 零改动。`BattleUnitFactory` / `Hero` / `NPC` / `BattleNpc`
的构造参数仍为 `BattleUnitContext`，只是注入源由 `session` 换成 `BattleUnitCapabilitySource`。

### D5 · BattleSession 脱身而非「搬万能类」

不把 209 方法平移到另一个万能类。消费点按窄接口注入具名承载者后，`BattleSession` 上为
`implements BattleContextView` 而存在的薄委托壳失去调用点，逐批删除；保留 A1 白名单职责。
`BattleUnitCapabilitySource` 只承接「单位单字段句柄」这一必要角色，方法全部委托到具名承载者，自身无业务实现体。

### D6 · 源码锁真红纪律

每批改装配前注入旧写法使锁 FAIL（RED=1），完成后 GREEN=0；不降低断言强度。

### D7 · 订正点：BattleUnitContext 不能物理删除

报告要求「删聚合契约」。实测 `GameUnitUtils` 单字段句柄模型要求存在一个实现全部 14 窄接口的对象，否则
12 个 typed getter 无法工作。订正为：**删 `BattleContextView`（冗余聚合层），保留 `BattleUnitContext`
但重新定位**——从「`BattleSession` 实现的聚合契约」变为「单位能力源句柄接口」，由具名承载者
`BattleUnitCapabilitySource` 实现。`BattleSession` 不再实现任何能力接口，报告核心目标达成。

### D8 · 行为等价性论证

当前链：`消费点.(residualFacade|session).xxx()` → `session.xxx()` → `notifyGateway / 承载者.xxx()`。
订正后链：`消费点.(具名承载者|handle).xxx()` → `承载者 / notifyGatewayImpl.xxx()`。
转发目标相同、参数相同、线程归属相同（同一 `BattleActorRuntime` 单虚拟线程），仅去掉一层间接跳转，
语义 / 协议 / 数值 / 时序逐字不变。

## Architecture Principles Compliance

逐条对照 `openspec/architecture-principles.md` 检查清单 1~20（v1 表大部分仍成立，本版更新触及项）：

| # | 检查项 | 如何满足 |
|---|---|---|
| 1 | SRP | 断链后 `BattleSession` 只做 DI 根 + 生命周期 + 线程边界 + 装配；5 个 GAP 承载者各只承接一个窄接口能力域；`BattleUnitCapabilitySource` 只承接单位句柄分派。 |
| 2 | OCP | 新增能力通过新承载者类扩展，不改既有 service 方法体；对外签名逐字保持。 |
| 3 | LSP | `GuideBattleSession extends BattleSession` 的覆写与 `getClass()` 多态自检测保持；去掉 `implements` 不改继承链行为。 |
| 4 | DIP | 装配层按窄接口注入具名承载者，消费点静态声明全是窄接口，不依赖 `BattleSession` 具体类型。 |
| 5 | ISP | 删 `BattleContextView`；新增 `BattleNotifyGatewayHandle` 只实现出站能力域；GAP 接口按能力域各自独立。 |
| 6 | LoD | 单位侧经 `BattleUnitCapabilitySource` 按窄接口分派，依赖单向 controller→service→dao→pojo。 |
| 8 | A1 BattleSession 边界 | 本轮不改 `BattleSession` 业务实现，只去掉 `implements` 与失去调用点的契约委托壳；门禁/装配/薄转发不变。 |
| 9 | A2 编译期 DI 单一入口 | 承载者由 `BattleAssembler` 手工装配（既有先例，不进 Dagger provider）；无 `getInstance()` / 容器反查 / Spring 注解。 |
| 13 | A6 完整复刻、无死代码 | 不借「删死代码」减行；只删换源后确无调用点的契约壳，逐批实证。纯结构重构，不涉 C++ 语义。 |
| 17 | A10 一文件一主体 / 无语法糖 | 每个新承载者一个 `.java` 一个顶层类型，无嵌套/匿名类/lambda/方法引用/任何 `switch`；`check_hotswap_shape.py --all` 验证。 |
| 18 | A10 P1/P5/P6 结构变更 | 删 `implements` / 接口 / 类是结构变更：本次为**停服更新**语义（正常重启，非 patch 发布）。 |
| 19 | A10 J1~J4 | 新承载者恰好一个 `InBattle*` 契约、常量放 `BattleWorldConsts`、无无序列化语义 `transient`、类名后缀与层次一致；`check_layer_hygiene.py`（第 11 步）验证。 |
| 20 | 规模 ≤2000/200 | 新承载者均远小于阈值；`BattleSession` 有效行应下降而非上升；`check_java_size.py --all`（第 12 步）验证，不进 allowlist。 |

其余门禁：线程归属三作用域（第 3 步）——新增承载者是 in-battle 作用域、owner 为 `BattleActorRuntime`
单虚拟线程，不引入锁/并发容器/volatile/Atomic*（`BattleNotifyGatewayHandle.delegate` 是装配期一次写入、
运行期只读的普通字段）；docs-information-architecture（第 10 步）——报告文件已按 NN- 前缀 + front matter
+ 索引登记规范化；DI 契约覆盖（第 4 步）——每个新承载者恰好实现一个 `InBattle*` 契约。

## Risks / Trade-offs

- **[环风险]** 直接替换高层承载者会成环 → D1 顺序不可换；每批 `mvn -pl scene-server -am clean compile
  -DskipTests` 验证编译期 DAG。
- **[报告数据偏差]** 「16 方法纯实现」不成立 → 本版 D2 改为窄解环句柄，高层出站能力保持 `BattleNotifyGatewayImpl`。
- **[调用点扩散]** 49 注入点 / 约 8000 关联调用点 / 15 个源码锁 → 换注入源而非改声明，按层分批，
  每批独立定向 + 全量 `mvn test` + `check_all.py` 12 步 + 本地 commit，SHALL NOT 一次性全量改写。
- **[单字段句柄]** `GameUnitUtils` 12 个 typed getter → D7 订正：`BattleUnitContext` 保留、换实现者。
- **[测试桩]** 大量 `mock(BattleContextView.class)` → L4/L5 同步改测试桩为窄接口 mock 或新句柄，
  删除 `BattleContextView` 前必须完成，否则编译失败。
- **[多态语义]** `getClass()` 子类覆写自检测、引导步骤入口 → 保留在 `BattleSession`。
- **[CRLF/编码]** 既有 Java 文件纯 CRLF → 改动前用 Python 实测行尾按原行尾构造追加；新文件 UTF-8 无 BOM + LF。

## Migration Plan

1. L1~L5 逐批：实测 → 建承载者 / 换注入源 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
   `python scripts/ci/check_all.py`（12 步）→ 本地 commit（不 push）。
2. 每层独立可回滚（git revert 单个 commit）；任一环节 RED 即停在该批，不带病进入下一层。
3. 全部完成、`openspec validate --changes` 通过后再同步主 spec 并归档。
4. 部署为停服更新（结构变更，非 patch 热更）。

## Open Questions

无。v1 的 L1 证伪已按二次实测裁决；`BattleUnitContext` 保留为句柄接口是 D7 的实证订正。
执行期若发现新的构造实参偏差，在对应批次 tasks 备注中据实登记，不改变本版分层结构。
