# Design（伤害效果服务逐级 bind 与静态兜底调用链实证）

## Context（实证）

剩余 11 条里，`DamageEffect|DamageService` 是运行期效果对象的字段初始化：
`private final DamageService damageService = new DamageService();`。
`DamageEffect` 无契约族（SkillEffect 子类），`BattleGraphInitializer` /
`SkillEffectFactory` 也无契约族，只有链上的 `BattleEffectFactory` 声明
`InBattleService`；因此按 `check_cross_scope_dependency.py` 的
`cross_refs()` 口径，只要 `BattleEffectFactory` 侧只用**方法参数**转发，
整条链 SHALL NOT 新增跨族字段 / 构造参数引用。

本批同时先尝试了 `GameUnitQueryService` 6 条静态兜底的完整调用链迁移，
实证结论见 D3（阻断并回退），故本批只销 1 条。

## Decisions

### D1 逐级 bind 下传形态

- `DamageService` 补 `@Inject` 无参构造，第 4 步新增
  `inject@DamageService` 锚点判 `ProcessService` / process 合规。
- `BattleGraphInitializer`（无契约族）的 `@Inject` 构造加
  `DamageService damageService` 参数并存为 `final` 字段；
  `initialize()` 在既有 `effectFactory.bindAccessFallback(...)` 之后调用
  `effectFactory.bindDamageService(damageService)`。
- `BattleEffectFactory`（`InBattleService`）只加
  `bindDamageService(DamageService damageService)` **方法参数**，转发给
  `effectFactoryDelegate.bindDamageService(...)`，SHALL NOT 加字段
  （否则 `DamageService` 作为未登记且非只读的跨族 target 会报
  `UNDECLARED_CROSS_SCOPE_TARGET`）。
- `SkillEffectFactory`（无契约族）加 `damageService` 字段与
  `bindDamageService(...)`，`createEffectInternal` 把该实例作为
  `DamageEffect` 的第 6 个构造参数传入。
- `DamageEffect` 删除字段初始化，改由构造参数接收，伤害计算调用逐字不变。

这与 `bindCapabilityProvider` / `bindAccessFallback` 的既有级联形态同源，
也复用 `BattleGraphInitializer` 后置 bind 解环先例（里程碑 design D3 Risks）。

### D2 测试夹具适配

11 处直接 `new DamageEffect(...)` 的测试显式传 `new DamageService()`
（`src/test` 不在第 18 步判定面）；`QuerySupport.factory()` 与
`QuerySupport.access()` 两处夹具都增加 `bindDamageService(new DamageService())`。
实测只补 `factory()` 时 `GameUnitTest.testAiBehaviorServiceAutoAttackInBattleSession`
仍失败：`new Skill(cfg, caster, QuerySupport.access())` 走的是 `access()` 自建的
`BattleEffectFactory` → 另一个 `SkillEffectFactory` delegate，未绑定
`DamageService` 时 `DamageEffect.applyDamage` 的 NPE 被
`BattleEffectManager` 的 `catch (Exception)` 吞掉，表现为「AI 普攻未造成伤害」。
`SkillEffectChainNarrowingTest` 断言的 `new SkillEffectFactory()` 源码形态保持不变。

### D3 `GameUnitQueryService` 6 条迁移实证阻断（本批回退，留档）

先按「3 个静态 `getXxxAccess` 改实例方法并注入
`BattleUnitAccessFallbackService`、44 处静态形式调用点改
`unit.getBattleSession()`」实施，Dagger 编译先报
`Dagger does not support injection into private fields`，改为
`@Inject` 有参构造 + 无参兼容构造后编译通过；但全库测试报
`Tests run: 1388, Failures: 9, Errors: 144`，全部为
`GameUnitQueryService.getXxxAccess(...)` 返回 null 后的 NPE。

根因：622 处测试直接 `new GameUnitQueryService()` 且使用无 session 的
`GameUnit`，历史语义依赖「无 session 时 `new` 一份无状态 service 兜底」。
去掉 `new` 后无 fallback 也无 session，能力域只能返回 null。
因此该 6 条 SHALL 作为**专门子批**：先把测试夹具统一迁移到
`QuerySupport.access()` 提供的图构造能力域（或让
`GameUnitQueryService` 的无参兼容构造经后置 bind 拿到 fallback），
再收口；SHALL NOT 靠造平行无契约能力域实现或扩具名例外绕过。
本批已完整回退该尝试的代码与基线改动，`di_single_track_allowlist.txt`
仍保留这 6 条。

### D4 门禁口径

- 第 4 步：`points=355 compliant=293 exempt=62 allowlisted=0 violations=0`。
- 第 18 步：hits 与 allowlist 同降 1 条（11 → 10），无
  `UNDECLARED_DI_NEW` / `STALE`；`RUNTIME_OWNER_CREATIONS`（22）/
  `NAMED_ASSEMBLY_FACTORIES`（4）与具名真红、S19 计数锁零改动。
- 第 14 步跨族引用零变化（方法参数不计入 `cross_refs()`）。

### D5 后续路径

剩余 10 条：`GameUnitQueryService` 6 条按 D3 结论做夹具先行子批；
`RobotBtUtil` 2 条、`SightSystem|SightNotifyService`、
`BattlePlayerRuntimeService|PlayerRegistry` 按各自形态收口。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：级联只经方法参数下传、无跨族字段、
基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
构造签名变化属 P1 结构变更，发布走停服更新，不作 hotfix patch。
