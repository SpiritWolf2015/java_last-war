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
