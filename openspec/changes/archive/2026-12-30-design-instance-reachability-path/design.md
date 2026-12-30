# Design（44 处调用点的实例可达路径）

## Context（实证）

第二十二批 design D3 实证：`GameUnitQueryService` 的 3 个静态能力域入口
（`getMovementAccess` / `getBehaviorAccess` / `getCombatAccess`）若直接去掉
6 个 `new` 兜底，622 处测试会因无 session 单位取到 null 能力域而 NPE；把
44 处**静态形式**调用点简单改成 `unit.getBattleSession()` 也报
`9 failures / 126 errors`（全是 session 为 null 的 NPE）。D3 结论：下一子批
SHALL 先设计这些调用点的实例可达路径（窄接口 / 方法参数 / 工厂下传），再收口
6 条基线，SHALL NOT 靠造平行无契约能力域实现或扩 `RUNTIME_OWNER_CREATIONS` 绕过。

本批实测口径（2026-12-30）：44 处静态形式调用点分布在 11 个生产文件：

| 分组 | 文件 | 处数 | 宿主契约 / 层次 |
|---|---|---|---|
| A1 | `battle/world/GoodsSlotTable.java` | 13 | `InBattleDao` |
| A2 | `battle/system/HeroAutoAttackService.java` | 3 | `InBattleService` |
| B | `process/BattleUnitBehaviorService.java` | 2 | `ProcessService` + `BattleUnitBehaviorAccess` |
| B | `process/BattleUnitCombatService.java` | 14 | `ProcessService` + `BattleCombatAccess` |
| B | `process/DamageService.java` | 2 | `ProcessService` |
| C | `buff/AttributeModificationRecord.java` | 1 | 无契约运行期值对象 |
| C | `buff/BuffInstance.java` | 3 | 无契约运行期值对象 |
| C | `passive/PassiveSkillInstance.java` | 3 | 无契约运行期值对象 |
| C | `passive/effect/PassiveEffectBloodSeek.java` | 1 | 无契约运行期值对象 |
| C | `passive/effect/PassiveEffectRebound.java` | 1 | 无契约运行期值对象 |
| C | `passive/effect/PassiveEffectRelive.java` | 1 | 无契约运行期值对象 |

契约族与门禁交叉实证：

1. **A1 不能注入 service 类或窄接口**。`BattleLayerContractTest.daoDoesNotDependOnUpperLayers()`
   对 `InBattleDao` 实现类的**字段、构造参数、方法参数与返回类型**逐一断言
   `InBattleService.isAssignableFrom(type)`，`GameUnitQueryService` 与
   `BattleUnitAccessFallbackService` 都是 `InBattleService` ⇒ 注入即 FAIL；
   `check_layer_hygiene.py` 的 `hidden_upper_interfaces()` 实测
   `BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess`
   均为 `['Controller','Service']` 的隐性上层窄接口，`InBattleDao` 以**字段**
   持有它们即触发 J5（基线已清零，无条目可放行）。J5 只判 `info.fields`，
   `daoDoesNotDependOnUpperLayers` 不把窄接口计入上层契约 ⇒ **方法参数**下传窄接口
   是 A1 唯一合规形态。D3 的「13 处可同族注入 `GameUnitQueryService`」据此订正。
2. **B 不能注入跨族 InBattle 类型**。`check_cross_scope_dependency.py` 的
   `cross_refs()` 只统计**字段与构造器参数**的跨族引用，`GameUnitQueryService`
   已按 `battle-owned|3` 登记，新增即 `REFS_INCREASE`；
   `BattleUnitAccessFallbackService` 未登记，新增即 `UNDECLARED_CROSS_SCOPE_TARGET`。
   普通方法参数不进该判据。三个 B 宿主彼此同为 `ProcessService`，
   **同族字段 / 后置 bind** 不新增跨族引用计数。
3. **C 无契约值对象不在跨族 / J5 / X2 / X3 判定面**。三族门禁按 `implements`
   契约族（含继承链）选持有者，`check_cross_family_pojo_access.py` 的 X2/X3
   只判 controller / service，值对象无契约 ⇒ 工厂下传 `BattleUnitAccessFallbackService`
   既不计入第 14 步跨族引用，也不触发 J5 / X2 / X3。
4. `BattleUnitAccessFallbackService` 已由图注入三个 `BattleUnit*Service` 并提供
   逐字等价的 `getXxxAccess(GameUnit)` 实例方法；`BattleEffectFactory` 已持有
   `accessFallback` 并经 `bindAccessFallback(...)` 下传给 `SkillEffectFactory`。
   `QuerySupport.unitQuery()` 已把 622 处夹具统一到带 bind 的实例。
   因此「实例可达」不需要新造平行能力域实现，只需把既有实例沿合规通道送达 44 处。

## Decisions

### D1 三个静态入口改为实例委托，6 个 `new` 兜底退场

`GameUnitQueryService` 的 3 个能力域入口由 `static` 改为实例方法，委托
`accessFallback.getXxxAccess(unit)`；删除 `new BattleUnitBehaviorService(...)` /
`new BattleUnitCombatService(...)` / `new BattleUnitMovementService(...)` /
`new NpcAiKindService(...)` / `new NpcService()` / `new UnitCapabilityProvider()`
6 个兜底与相关 import。`bindAccessFallback(...)` 与 `@Inject` 无参构造保持不变。
图构造路径由 `BattleGraphInitializer` 构造期绑定、standalone 路径由
`QuerySupport.unitQuery()` 绑定，两条语义与历史 `session != null ? session : new Xxx`
逐字等价。6 条 `runtime-owner` 基线随之销项（10 → 4）。

### D2 A 组（16 处）：同层注入 + 方法参数下传窄接口

- **A2 `HeroAutoAttackService`（3 处）**：`InBattleService` → `InBattleService`
  同族同层，`@Inject` 构造直接加 `GameUnitQueryService` 参数，调用点改实例形式。
- **A1 `GoodsSlotTable`（13 处）**：按 Context 实证 1，8 个含调用的具名入口
  （`clearGoodsSlot` / `resetGoodsStateAt` / `swapGoodsSlots` / `changePersonalCp` /
  `changeTeamCp` / `updateGoodsAttribute` / `mountPassiveSkills` / `unmountPassiveSkill`）
  各加一个能力域窄接口参数（`BattleUnitBehaviorAccess` 或 `BattleCombatAccess`），
  dao 内不再解析能力域。主调用方 `BattleGoodsRuleService`（`InBattleService`）
  注入 `GameUnitQueryService` 后由 `getXxxAccess(hero(...))` 解析并传入；
  `BattleCapabilityBundle` / `BattleUnitCapabilityGatewayImpl` 等既有能力域实现者
  传自身（`this`），保持「本场实例优先」原语义。窄接口只出现在**方法参数**，
  SHALL NOT 变成 dao 字段。

### D3 B 组（18 处）：同族静态路由 + 同族字段 / 后置 bind

新建 `process/BattleUnitAccessRouting`（**无契约**纯静态无状态工具），
三个入口 `combatAccess(GameUnit, BattleUnitCombatService)` /
`behaviorAccess(GameUnit, BattleUnitBehaviorService)` /
`movementAccess(GameUnit, BattleUnitMovementService)` 逐字实现
`session != null ? session : fallback`。这是第二十批 `HeroGoodsSlotService` /
`AStarPathFinder` 静态归一的同形态延伸，SHALL NOT `new` 任何契约类，
SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`。

**实证订正**：初版曾让本类声明 `ProcessService`，第 17 步
`check_cross_family_pojo_access.py` 随即报 `X3 calls=3`——Process 族 service
对 `GameUnit`（`InBattlePojo`）接收者调用 `getBattleSession()` 属跨族碰 pojo。
两种候选修法里，「把 pojo getter 收口到 InBattle 同族静态方法」会让
`GameUnitQueryService` 重新引用聚合契约 `BattleCapabilityBundle`，与
`RuntimeObjectContextNarrowingTest` 的「四层职责类 SHALL 零聚合契约引用」锁冲突；
故按 `禁止手写进程级单例.md` 的「纯粹无状态工具类」例外取消契约声明：
X3 只按声明契约族选 controller / service 持有者，无契约静态工具不在判定面，
J2（无受控后缀）/ 第 4 步（不被 DI 构造）/ 第 3 步（无契约声明）均不触发。

三个宿主按同族形态拿 fallback，复用 `BattleGraphInitializer` 后置 bind 解环先例：

- `BattleUnitCombatService` 的 `@Inject` 构造加 `BattleUnitBehaviorService` 与
  `BattleUnitMovementService`（同族，图中已存在，无环）；
- `BattleUnitBehaviorService` 保持 `@Inject` 构造只有 `NpcAiKindService`，
  新增 `bindCombatService(...)` / `bindMovementService(...)` 后置 bind（**方法参数**，
  不进第 14 步判据），由 `BattleGraphInitializer` 装配期调用，避免
  combat ↔ behavior 的 Dagger 环；
- `DamageService` 保持 `@Inject` 无参构造，新增 `bindCombatService(...)` 后置 bind，
  `QuerySupport.factory()` / `access()` 等夹具同步补 bind，保证 standalone
  `calculateCombatDamage` 的 fallback 非 null。

18 处调用点统一改为 `BattleUnitAccessRouting.xxxAccess(unit, <同族字段>)`。

### D4 C 组（10 处）：工厂下传既有 `accessFallback`

`BattleEffectFactory`（已持有图构造的 `accessFallback`）创建 `BuffInstance` /
`PassiveSkillInstance` 时把该实例作为构造参数下传；`BuffInstance` 再传给
`AttributeModificationRecord`；`PassiveSkillInstance` 传给
`PassiveEffectService.create(...)`，由三个 `PassiveEffect*` 构造接收。
10 处调用点改为 `accessFallback.getXxxAccess(unit)`。值对象只以**构造参数 + 字段**
持有回退服务，无契约族声明，不 new 六类契约类，不新增跨族引用计数。

### D5 门禁口径与执行点

- 第 18 步：`hits=10 → 4 / allowlist=10 → 4`，销掉的 6 条全是
  `GameUnitQueryService.java|<Type>|runtime-owner`；`RUNTIME_OWNER_CREATIONS`
  与 `NAMED_ASSEMBLY_FACTORIES` 两个有限集合保持零变化，SHALL NOT 追加条目。
- 第 4 步 `--enforce-no-new`：不新增 InBattle 三层类的 `new`；
  `inject@` 锚点数守恒（只改参数，不改构造点数量），语义锁计数断言同步。
- 第 14 步：`cross_scope_dependency_allowlist.txt` 计数零变化（同族字段 /
  方法参数 / 无契约值对象均不计入跨族引用）。
- 第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步保持绿；
  `check_hotswap_shape.py` 的 H1/H2/H3 对新静态路由类生效（一主体、无 lambda / switch）。
- 编译期图由 Dagger 注解处理器校验新增 `@Inject` 构造参数可解析且无环；
  全库测试验证 622 处夹具与 44 处调用点迁移后的语义。

### D7 实施结论（实测）

- 第 18 步 `hits=4 / allowlist=4 violations=0`，销掉的 6 条全为
  `GameUnitQueryService.java|...|runtime-owner`；`RUNTIME_OWNER_CREATIONS`（23 条）
  与 `NAMED_ASSEMBLY_FACTORIES`（4 条）零变化。
- 第 17 步曾因路由类声明 `ProcessService` 报 X3，按 D3 实证订正后归零；
  第 14 步 `refs=159 targets=55 allowlist=45 violations=0`（计数零变化），
  第 4 步 `points=355 compliant=293 exempt=62 violations=0`（`inject@` 锚点守恒），
  第 11 / 13 / 15 / 16 步全绿，Checkstyle 12 条行宽违规已折行清零。
- 源码形态锁同步：`ConsumerSiteNarrowingTest` 的 3 个兜底局部变量 / 3 条
  `return session != null ? session : new XxxService(...)` 断言改为锁定
  「3 个实例委托 + 零手写 `new` 兜底 + 路由类 3 处窄局部变量」，
  `RuntimeObjectContextNarrowingTest` 的零聚合契约锁保持原样通过。
- 夹具补绑定：`QuerySupport.buffManagerFactory()` 给 `BattleEffectFactory`
  bind `access()` 与已绑定 combat 的 `DamageService`，`access()` / `factory()` /
  `combatService()` 同步补后置 bind；否则 standalone Buff 心跳会因
  `BuffInstance.combatAccess()` 取到 null 而 NPE（实测 2 个 error）。
- 全 18 步 exit=0、全库测试 1388→0 失败 / 0 错误、5 个 `.proto` 与只读外部源码零改动。

### D6 实施顺序（先可达、后删兜底）

1. 落 D2 / D3 / D4 三类可达路径（44 处调用点 + 构造 / bind / 下传 / 夹具）。
2. 落 D1，删 6 个 `new` 并把 3 个入口改实例委托。
3. 销 6 条基线，同步主 spec 与语义锁，跑全 18 步 + 全库测试 + validate。

SHALL NOT 在可达路径未就绪时先删兜底（第二十一 / 二十二批两次实证回退的教训）。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：dao 不反向依赖 service、service 不跨族注入、
新工具一文件一主体、基线只减不增。不新增 Spring 注解、不新增业务单例、
不改 `BattleSession`、不改消息 ID / 线格式、不动只读外部源码；
构造器与字段形态变化属 P1 / P6 结构变更，发布 SHALL 走停服更新，不作 hotfix patch。
