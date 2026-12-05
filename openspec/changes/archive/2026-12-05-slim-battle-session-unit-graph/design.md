# Design（2026-12-04 · 真正瘦身 / 单位对象图彻底拆分）

> 用户裁定：连续做完 B1~B4、彻底拆分 `GameUnit` 对象图、接受行为等价性风险与远超 A 的规模。
> 本 change 推翻 A 的 D6 边界（「方法体瘦身不可达」），在放宽行为等价约束后执行真正瘦身。

## Context

### 立项与实测（2026-12-04 全库实测）

| 项 | 实测值 |
|---|---|
| `BattleSession` public 方法 | 289（正则口径；A 归档记 294，差异为折行签名） |
| 其中纯委托方法 / 复杂体 | 179 / 110 |
| `gateHelper.` / `guardVoid(` | 33 / 28 |
| 委托目标 top | `unitCapabilityGateway` 94、`notifyGateway` 34、`lookupGateway` 18、`partialGateway` 18、`spawnSystem` 14、`notifyService` 12、`heroAiQueryService` 12、`configLookup` 10 |
| `BattleUnitCapabilitySource` | 1169 行 / 213 `@Override` / 884 有效行，**213 方法全部委托回 `session`** |
| 单位对象图 | `GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` 共 14 处 `BattleUnitContext` 引用 |
| `GameUnitUtils` 调用面 | 1410 处 / 195 文件（生产 719、测试 691），`getCombatAccess` 419 |
| 生产具体类型调用 | 251 个不同方法名落在 `session` / `battleSession` 变量上 |
| `GuideBattleSession` 覆写 | `supportsGuideBattleSpecialization` + 3 个生命周期钩子 |

### A 留下的结构

`BattleAssembler` 在 `:174` 早构造 `unitCapabilitySource`（只依赖 `session`），中间 207-246 构造
15+ service 时把它作为全部 14 个窄接口的实参，末尾 252-262 才构造 `messageGateway` /
`notifyGateway` / `partialGateway`。A 用「万能转发类 + 回根对象委托」打破构造环；B 要删掉这个
万能类，必须保留「早构造 + 运行期延迟解引用」的性质，但把职责按能力域拆开。

## 实施前实证订正（2026-12-04 · B1 动手前）

> 立项时的 D1/D2 为规划口径；B1 动手前对现行代码逐项实测后按本节订正落地路径，
> 目标与用户裁定不变（真正瘦身 / 彻底拆分 / 接受行为等价性风险）。本节为实施事实留档。

### 实测与偏差

| 项 | 立项口径 | 实测 | 影响 |
|---|---|---|---|
| 能力域承载者 | 复用 3 + 新建 7 | **复用 8 个现成 `*Impl`**：`BattleUnitCapabilityGatewayImpl`(3 接口/94 方法)、`BattleLookupGatewayImpl`(4 接口)、`BattleConfigLookupImpl`、`BattleIdentityAccessImpl`、`BattleRobotSkillMemoryAccessImpl`、`BattleMessageGatewayImpl`、`BattleNotifyGatewayImpl`、`BattlePartialCapabilityGatewayImpl`(18 纯委托、不 implements 任何窄接口) | D1 表格按实测重列，新建数收敛 |
| `BattleOutboundGateway` | 并入 `BattleNotifyGatewayHandle` | 20 方法**无任何 `*Impl` 实现**（`BattleNotifyGatewayImpl` 只 implements `BattleNotifyGateway`），由 `BattleSession` 契约方法委托到 notifyService / sightSystem / outbound | 须单列一个早构造 Handle implements 该 20 方法 |
| `BattleSession` 装配 getter | 新增约 25 个 | 已有 `attachServices(BattleAssembler)` 注入 60+ 字段与 `getThreadContext` / `getPlayerRuntimeService` / `getFinishRules` 等 getter | B1 只补缺口 getter，不新建 25 个 |
| 运行期委托链 | 承载者经 getter 取 service | 现状是**两层**：`service → unitCapabilitySource(早构造万能转发) → session 契约方法 → *Impl/service` | B1 换源即把 service 实参按窄接口换成具名承载者/Handle，B3 再删 session 契约壳 |
| 5 个 GAP 接口 | 新建 5 承载者逐字生成方法 | 51 方法里 **18 个已在 `BattlePartialCapabilityGatewayImpl`**，余 33 个在 `BattleSession` 且含 11 门禁 / 12 覆写 / 9 传 `this`·写字段·私有依赖（该类注释「阶段 B 3.3e / D15」既有实证） | 用户放宽约束后须**逐个改写**（去门禁、`addEffectsFromCfg` 反射覆写检测改 guide 标志、传 `this` 改 bundle、写字段改 service），SHALL NOT 逐字生成 |
| `BattleUnitContext` 生产引用 | 单位对象图 14 处 | 实测 **6 处**，全在 `GameUnit`/`Hero`/`NPC`/`BattleNpc`/`BattleUnitFactory` 构造链；无任何 service 以它为构造参数 | B2 改对象图即可，service 参数无需改类型 |
| `GameUnitUtils` | 12 个 typed getter | 实测 **15 个**，全部 `unit.getBattleSession()` 转型；1410 调用点调用的是 getter 本身 | 改 getter 实现从 bundle 取字段，**1410 调用点签名零改动** |
| `BattleSession` public 方法 | 289（正则口径） | 291；委托目标分布：`unitCapabilityGateway` 94、`notifyGateway` 34、`lookupGateway` 18、`partialGateway` 18、`configLookup` 10、`this` 自调用 9、复杂体/门禁/覆写/装配 82+ | 179 纯委托壳 + 82 复杂体 + 9 自调用的删法与迁移量按此分布执行 |

### 换源映射（B1 · 按 service 构造参数窄接口 → 承载者）

| 窄接口参数 | 承载者 | 构造时机 |
|---|---|---|
| `BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` | `BattleUnitCapabilityGatewayImpl` | 早构造（现状 :180） |
| `BattleUnitLookup` / `BattlePlayerLookup` / `BattleIdentityAccess` / `BattleRobotSkillMemoryAccess` | `BattleLookupGatewayImpl`（或对应独立 `*AccessImpl`） | 早构造（:175） |
| `BattleConfigLookup` | `BattleConfigLookupImpl` | 早构造（:182） |
| `BattleNotifyGateway` | `BattleNotifyGatewayHandle`（新建，延迟解引用 `BattleNotifyGatewayImpl`） | 早构造 |
| `BattleOutboundGateway` | `BattleOutboundGatewayHandle`（新建，延迟解引用 notifyService / sightSystem / outbound getter） | 早构造 |
| `BattleMessageGateway` | `BattleMessageGatewayHandle`（新建） | 早构造 |
| `BattleEffectChainAccess` / `BattleUnitSpaceLookup` / `BattleGuideAccess` / `BattleLifecycleAccess` / `BattlePlayerIntentLookup` | 新建 5 个 GAP 承载者（委托到 `BattlePartialCapabilityGatewayImpl` + session 装配 getter） | 早构造 |

service 构造参数窄接口实测命中：`BattleNotifyGateway`(8 处 service)、`BattleOutboundGateway`(4)、
`BattleEffectChainAccess`(9)、`BattleUnitSpaceLookup`(8)、`BattleIdentityAccess`(10)、
`BattleConfigLookup`(8)、`BattleUnitLookup`/`BattlePlayerLookup`(6)、`BattleGuideAccess`(3)、
`BattleLifecycleAccess`(2)、`BattlePlayerIntentLookup`(2)、`BattleMessageGateway`(1)。

### 订正结论

- D1 的「复用 3 + 新建 7」改为「复用 8 + 新建 5 GAP 承载者 + 3 个 Handle + 1 个 Bundle」；
  `BattleNotifyGatewayHandle` 不再承接 `BattleOutboundGateway`，后者单独一个 Handle。
- D2 的「新增 25 个装配 getter」改为「补齐缺口 getter」。
- D7 源码锁真红纪律、B1~B4 分批顺序、Goals / Non-Goals 与用户裁定均不变，
  仅把实现清单对齐现行代码。

### B1 实施复核（2026-12-04）

> B1 代码落地后据实补记，修正上文订正节的两处口径并锁定终态。

- **订正节「`BattleOutboundGateway` 20 方法无任何 `*Impl` 实现」表述不准**：实测
  `BattleNotifyGatewayImpl` 的 38 个方法里**包含该 20 个方法**（只是未声明 implements）。
  故 `BattleNotifyGatewayHandle` 同时 implements `BattleNotifyGateway, BattleOutboundGateway`，
  委托回根对象契约方法即可，无需独立实现 20 方法体。
- **5 个 GAP 接口有 2 个继承父接口**：`BattleUnitSpaceLookup extends BattleUnitLookup`、
  `BattlePlayerIntentLookup extends BattlePlayerLookup`，生成承载者时递归父接口方法
  （16 / 12 方法），否则编译报未实现父接口抽象方法。
- **B1 承载者委托回 `BattleSession` 契约方法**（行为逐字不变、零门禁改动），因此本批
  **不动 `BattleSession`**；tasks 1.4 的「装配 getter」按实证推迟到 B3（删契约壳、把承载者
  委托目标改为具名承载者/service 时一并补齐）。
- **换源映射按 service 构造参数窄接口顺序精确落地**：17 个 `new Xxx(...)` 调用点按参数
  类型换源；`unitCapabilitySource` 仅剩字段声明 / 赋值与 `BattleUnitFactory` 构造 3 处
  （B2 删类时一并收口）。
- **源码锁演进（D7）**：`BattleThreadGateNoDuplicationTest` 的 `L0_CARRIERS` 纳入 5 个新
  承载者、`*Impl.java` 计数 8→13；`SightSystemConstructorNarrowingTest` 断言换源后写法并
  加对称断言消除万能转发类注入。未降低断言强度。
### B2 实施复核（2026-12-04）

> B2 代码落地后据实补记。本批按「每批全绿可回滚」收窄范围，删两类推迟到 B3。

**立项预估与实测不符**：立项预估「1410 个 GameUnitUtils 调用点签名不变」只覆盖 typed getter
调用面；实测删除 `BattleUnitContext` 会连锁破坏 689 处 `BattleUnitCapabilitySource` 测试桩
（80 文件）与 10 个 A 阶段源码锁，且把 `GameUnit.getBattleSession()` 返回类型改成 bundle 后
所有 `thenReturn(BattleUnitCapabilitySource)` stub 类型不匹配（实测 200+ 编译错误）。
三者与「删 BattleSession 契约方法」强耦合，SHALL 在同一批收口，不宜拆散到 B2。

**B2 实际落地**：
- `GameUnit` 新增 14 个按能力域的 `private final` 窄接口字段（对应 `BattleUnitContext` 的
  14 个父接口），全部指向原 `battleSession` 聚合句柄；**保留 `getBattleSession()` 返回类型
  `BattleUnitContext` 与全部构造签名**，故 1410 调用点、689 测试桩、单位构造链零改动。
- `GameUnitUtils` 14 个 typed getter 改为「能力域字段优先 + `getBattleSession()` 兜底」：
  真实构造单位走能力域字段，mock 单位走原 stub；行为逐字不变。
- 演进 `ConsumerSiteNarrowingTest` / `RuntimeObjectContextNarrowingTest` 两个源码锁到 B2
  终态（锁定字段优先写法与兜底次数），未降低断言强度。
- 由 bundle 注入生产单位对象图（B1 已把 service 构造实参换成具名承载者）留待 B3 与删类一并收口。

**验收**：scene-server 1282 用例 + 全量 `mvn test`（8 模块）+ `check_all.py` 12 步 ALL PASSED。
### B3 前置实证（2026-12-04 · 目标可达性边界）

> B3 动手前对 `BattleSession` 的 174 个纯委托方法做全库调用点实证，结论留档。

- 实测口径：从 `BattleSession.java` 提取方法体首行委托到 `unitCapabilityGateway` /
  `notifyGateway` / `lookupGateway` / `partialGateway` / `configLookup` 的方法，共 **174** 个；
  在 scene-server 的其它全部 `.java`（main + test）统计 `.方法名(` 出现次数。
- 结果：**174 / 174 全部有外部调用点，零调用点 = 0**。根因是 `BattleUnitCapabilitySource`
  的 213 个方法逐字委托回这些契约方法，且 689 处测试桩与 251 个生产具体类型调用点均经此链路。
- 推论：删 `BattleSession` 契约委托壳、删 `BattleUnitContext` 聚合接口、删
  `BattleUnitCapabilitySource` 三者**强耦合**，不存在「只删零调用死方法」的零风险瘦身路径；
  任一动作都必须同步重写 689 处测试桩、演进 10 个 A 阶段源码锁、迁移 251 个生产调用点，
  中间态不可编译，SHALL NOT 拆成「每批全绿可回滚」的小批次（与 D6 / Migration Plan 冲突）。
- 与 A 的 D6 结论一致并进一步量化：A 证「209 个方法不是薄委托壳」，B3 证「其中 174 个纯委托
  也全部被 213 方法回根委托链 + 测试桩锁定，零删除空间」。
## Goals / Non-Goals

**Goals**

- `BattleSession` 删除 209 个契约委托方法，收敛为 DI 对象图根 + 生命周期 + 线程边界 + 装配 +
  少量多态；`public` 方法数与有效行显著下降。
- `GameUnit` 改持按能力域的多个窄接口字段，由 `BattleUnitFactory` 注入 `BattleCapabilityBundle`。
- 删除 `BattleUnitContext`（聚合接口）与 `BattleUnitCapabilitySource`（213 方法万能转发类）。
- 每个窄接口有且仅有一个具名承载者；装配层按窄接口注入，编译期 DAG 零环。
- 全量用例 + `check_all.py` 12 步逐批全绿；仅本地 commit，不 push。

**Non-Goals**

- 不追求逐字行为等价：28 处 `gateHelper` 门禁按裁定去掉，`GuideBattleSession` 覆写迁移按
  「测试兜底」处理，允许可观测的行为差异由全量回归捕获。
- 不改 C++ 对齐语义 / 协议字段 / 线格式 / 战斗数值 / 线程模型（battle 单虚拟线程 actor 不变）。
- 不引入 Spring 注解 / 容器反查 / `getInstance()` / 裸虚拟线程 / lambda / 匿名类 / `switch` /
  锁 / 并发容器 / volatile / Atomic*。
- 不执行 `git push`。

## Decisions

### D1 · 承载者分工（复用 3 个 + 新建 7 个）

| 窄接口 | 承载者 | 状态 |
|---|---|---|
| `BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` | `BattleUnitCapabilityGatewayImpl` | 复用（早构造） |
| `BattleUnitLookup` / `BattlePlayerLookup` / `BattleIdentityAccess` / `BattleRobotSkillMemoryAccess` | `BattleLookupGatewayImpl` | 复用（早构造） |
| `BattleConfigLookup` | `BattleConfigLookupImpl` | 复用（早构造） |
| `BattleEffectChainAccess` | `BattleEffectChainAccessImpl` | **新建** |
| `BattleUnitSpaceLookup` | `BattleUnitSpaceLookupImpl` | **新建** |
| `BattleGuideAccess` | `BattleGuideAccessImpl` | **新建** |
| `BattleLifecycleAccess` | `BattleLifecycleAccessImpl` | **新建** |
| `BattlePlayerIntentLookup` | `BattlePlayerIntentLookupImpl` | **新建** |
| `BattleNotifyGateway` / `BattleOutboundGateway` | `BattleNotifyGatewayHandle` | **新建**（早构造，延迟解引用 `BattleNotifyGatewayImpl`） |
| `BattleMessageGateway` | `BattleMessageGatewayHandle` | **新建**（早构造，延迟解引用 `BattleMessageGatewayImpl`） |
| 单位侧字段集合 | `BattleCapabilityBundle` | **新建**（POJO，14 个窄接口字段 + getter） |

新建承载者均 `implements <单一窄接口>, InBattleService`，唯一字段 `final BattleSession session`，
方法体经 `session.getXxx()` 装配 getter 取真实承载者/service 后委托；自身无业务实现体、无门禁。

### D2 · 早构造 + 装配 getter 延迟解引用（无需 bind）

`BattleSession` 保留约 25 个「装配 getter」（`getUnitCapabilityGateway()` / `getNotifyGateway()` /
`getPartialGateway()` / `getSpaceService()` / `getSpawnSystem()` / `getWorldLifecycleService()` /
`getHeroAiQueryService()` / `getEffectChainFacade()` / `getEffectManager()` / `getUnitFactory()` …），
属 A1 白名单「装配」职责。承载者早构造（只依赖 `session`），`session.attachServices(this)` 后
getter 返回已装配实例；战斗逻辑在启动后才调用承载者，天然避开构造顺序环。相较 A 的
「万能类委托回契约方法」，差别是：承载者按能力域单一职责、getter 返回具名承载者而非调用
契约方法，因此 `BattleSession` 的契约委托方法可被删除。

### D3 · GameUnit 对象图拆分

`GameUnit` 声明按能力域的多个 `private final` 窄接口字段；构造函数接收
`BattleCapabilityBundle bundle`（1 个参数，替代原 `BattleUnitContext battleSession`），构造时把
bundle 的 14 个引用逐字段赋值。`Hero` / `NPC` / `BattleNpc` 构造参数类型改为 bundle（逐字保持
其余参数）。`GameUnitUtils` 12 个 typed getter 改为从对应字段取用，**1410 个调用点签名零改动**；
`getBattleSession()` 与 `getSession(GameUnit)` 随 `BattleUnitContext` 一并退场。

### D4 · 门禁按裁定退场

28 处 `guardVoid` 方法的能力改由对应承载者直接委托到 service（跳过 `shouldEnqueueToBattleThread`）。
理由：battle 逻辑层是单虚拟线程 actor，门禁在 owner 线程内本不触发；用户已接受行为等价性风险，
逐批靠全量 `mvn test` 与 `BattleFacadeBehaviorParityTest` 等回归兜底。`gateHelper` 字段与
`BattleThreadGateHelper` 依赖在契约方法删净后收敛到 A1 白名单的生命周期入口。

### D5 · GuideBattleSession 多态

`supportsGuideBattleSpecialization()` 由 `BattleGuideAccessImpl` 的 guide 标志（装配期按
`GuideBattleSession` 实例类型写入）承接；`processSpecializedHeartbeat` /
`processSpecializedTimeout` / `onBattleFinished` 3 个生命周期钩子保留在 `BattleSession` 继承链，
属 A1 白名单「少量多态」。

### D6 · 分批（连续执行，逐批 commit）

1. **B1 能力域承载者**：新建 7 个类 + `BattleSession` 装配 getter；`BattleAssembler` 早构造并换源；
   本批保留 `BattleSession` 契约方法，保证逐批可编译。
2. **B2 单位对象图拆分**：`GameUnit` 多字段 + bundle + `GameUnitUtils` typed getter；删
   `BattleUnitContext` / `BattleUnitCapabilitySource`。
3. **B3 根对象真正瘦身**：删 `BattleSession` 209 契约方法；改 251 个生产具体类型调用点。
4. **B4 多态与收尾**：`GuideBattleSession` 覆写、源码锁/测试适配、全量门禁、同步主 spec、归档。

### D7 · 源码锁真红纪律

每批演进锁定旧写法的源码锁（回添 `BattleUnitContext` / 万能转发类 / 回根对象委托即 FAIL），
不降低断言强度；`check_all.py` 12 步逐批全绿。

## Architecture Principles Compliance

| # | 检查项 | 如何满足 |
|---|---|---|
| 1 | SRP | 每个承载者只承接 1 个能力域；`BattleSession` 只做根 / 生命周期 / 门禁边界 / 装配。 |
| 4 | DIP | 消费点静态声明全为窄接口，注入源为具名承载者。 |
| 5 | ISP | 删聚合接口 `BattleUnitContext`；14 个窄接口各自独立承载者。 |
| 8 | A1 BattleSession 边界 | 删契约委托壳，保留白名单职责；不新增业务实现体。 |
| 9 | A2 编译期 DI 单一入口 | 承载者由 `BattleAssembler` 手工装配，无 Spring / `getInstance()` / 容器反查。 |
| 17 | A10 一文件一主体 / 无语法糖 | 每个新类 1 个 `.java` 1 个顶层类型，无嵌套 / lambda / 匿名类 / `switch`。 |
| 19 | A10 J1~J4 | 新承载者恰好 1 个 `InBattle*` 契约、常量放 `BattleWorldConsts`、无无序列化语义 `transient`。 |
| 20 | 规模 ≤2000/200 | 新承载者均远小于阈值；`BattleSession` 有效行显著下降。 |

其余门禁：线程归属——新承载者是 in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程，
唯一字段为构造期一次写入、运行期只读的普通引用；DI 契约覆盖——每个新承载者恰好实现 1 个
`InBattle*` 契约；docs——不涉及 `docs/` 新增，A 的报告已规范化。

## Risks / Trade-offs

- **[行为等价性风险]** 门禁退场与多态迁移可能改变边界时序；用户已裁定接受，靠全量回归兜底。
- **[构造环]** 承载者必须早构造且只依赖 `session`；D2 的 getter 延迟解引用是关键，顺序不可换。
- **[调用点扩散]** 251 个生产具体类型调用点 + 1410 个 `GameUnitUtils` 调用点 + 195 个测试文件，
  按批换源 / 改 getter 实现，SHALL NOT 一次性全量改写后统一验证。
- **[测试桩]** A 里把 `new BattleUnitCapabilitySource(session)` 注入了大量测试，B 删除该类后
  需同步改为 `BattleCapabilityBundle` 或对应承载者 mock。
- **[CRLF/编码]** 既有 Java 文件纯 CRLF → 用 Python 按原行尾构造追加；新文件 UTF-8 无 BOM + LF，
  经 `spotless:apply` 归一为工作副本 CRLF。

## Migration Plan

1. B1~B4 逐批：实测 → 改代码 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
   `python scripts/ci/check_all.py`（12 步）→ 本地 commit（不 push）。
2. 每批独立可回滚；任一环节 RED 即停在该批。
3. 全部完成、`openspec validate --changes` 通过后再同步主 spec 并归档。
4. 部署为停服更新（结构变更，非 patch 热更）。

## Open Questions

无。用户 2026-12-04 已一次裁定：连续做完 B1~B4、彻底拆分、接受行为等价性风险。

## B3 实施复核（2026-12-05 · 真正瘦身后）

### 落地终态

- `BattleSession` 1631 行 / 132 public 方法（A 终态 2555 行 / 291 public），删除 198 个契约委托壳；
  保留 DI 根 / 生命周期 / 线程边界 / 15 个装配 getter / 少量覆写桥接入口。
- `BattleCapabilityBundle` 由 B1 的 15 字段 POJO 演进为 `implements` 15 个能力域窄接口 +
  `InBattleService`，213 个能力方法委托到字段承载者（1206 行）。
- 删除 `BattleUnitContext.java` / `BattleUnitCapabilitySource.java`；`GameUnit` / `Hero` / `NPC` /
  `BattleNpc` / `BattleUnitFactory` 构造链改 `BattleCapabilityBundle`；`GameUnitUtils` 14 个 typed
  getter「字段优先 + `getBattleSession()` 兜底」保持。
- 测试桩：`TestCapabilitySource`（213 方法，按立项实测的委托目标映射分派到装配 getter / bundle /
  session 覆写桥接，支持 backend 与 useCarriers 模式）与 `TestBundles.from(...)` 替换 689 处测试桩。

### 实施中实证订正

1. **门禁未退场**：33 处 `gateHelper.` / 28 处 `guardVoid(` 属 A1 白名单生命周期 / 线程边界职责，
   不在 198 个契约委托壳集合内；D4「按裁定退场」据实订正为保留，spec delta 同步改写。
2. **承载者 SHALL NOT 委托回 bundle**：`BattleUnitSpaceLookupImpl` / `BattleNotifyGatewayHandle` /
   `BattleLifecycleAccessImpl` / `BattlePlayerIntentLookupImpl` 等 9 处曾委托到
   `session.getCapabilityBundle()`，而 bundle 的字段正是这些承载者，实测产生 99 个
   `StackOverflowError`；统一改到 `session.getXxx()` 装配 getter 或工具方法。
3. **mock session 的能力源句柄**：`@Mock` / `mock(BattleSession.class)` 加 `RETURNS_DEEP_STUBS`，
   链式 stub 与 verify 目标从 session 方法迁移到 `getCapabilityBundle()`；关键能力
   （`registerUnit` / `getSightSystem` / `getUnitFactory` 等）补 stub。
4. **测试子类覆写模式**：`FlyEffectTest` / `PassiveSkillSystemTest` 的 `RecordingSession` 复制
   `BattleSessions.create()` 的非 static 非 final 装配字段，并以 `bridgeToSession` +
   `useCarriers` 模式让桥接方法走覆写、其余能力走真实承载者。

### 回归与门禁

- `mvn -pl scene-server test`：1282 用例全绿。
- `mvn test`（8 模块）：BUILD SUCCESS。
- `python scripts/ci/check_all.py`：12 步 ALL CHECKS PASSED（含 204 条 Checkstyle
  LineLength / RegexpMultiline 违规，用安全折行器与注释紧贴修复清零）。
- `openspec validate --changes`：1 passed, 0 failed。
