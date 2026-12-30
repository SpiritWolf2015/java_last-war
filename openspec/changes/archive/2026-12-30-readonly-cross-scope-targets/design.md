# Design（跨族目标只读化后注入）

## Context（实证）

第十四批 design D3 实证：`InBattle*` 持有者注入 `Process*` 字段 / 构造参数会被
第 14 步 J10 只减不增基线以 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE` 阻断。
第十五批按「同族 / 无契约族 / 目标发布后只读」归类后收口 3 条。本批进一步按
`BattleSession拆分开发规则.md` 4.1.3（J10）的正向要求处理跨族边：

> 跨契约族以字段 / 构造参数引用的目标类型 SHALL 为发布后只读
> （`final` 类、全 `final` 字段、无裸数组、无非不可变集合、无写入方法）。

`check_cross_scope_dependency.py` 的 `readonly_reasons()` 返回空列表即为只读，
`evaluate()` 对未登记的只读目标直接豁免 `UNDECLARED_CROSS_SCOPE_TARGET`；
已登记但变只读会报 `READONLY_TARGET_REGISTERED` 强制销项。

逐条核对 3 个无状态 service 的形态：

| 类型 | 契约 / 注解 | 字段 | 方法 | `final` 后只读 |
|---|---|---|---|---|
| `HeroSkillChaseService` | `ProcessService` + `@BattleScope` | 无 | 5 个 `public boolean` 判定 | 是 |
| `GridNavMapFactory` | `ProcessService` + `@Inject` | 无 | `createDefaultBattleMap()` 返回只读 `GridNavMap` | 是 |
| `HeroGoodsSlotService` | `ProcessService` | 无 | 6 个 `public void setGoodsSlot` 重载 | 否（写入方法，留后续） |

## Decisions

### D1 两个目标改为发布后只读

`HeroSkillChaseService` 与 `GridNavMapFactory` 由 `public class` 改为
`public final class`，类级 Javadoc 补记「无状态且发布后只读，SHALL 保持
final 类、无字段与无写入方法」。二者本就无实例字段、无 `public void`、
无 `setXxx` / `bindXxx` 等 mutator，`readonly_reasons()` 实测为空列表。
`@BattleScope` / `@Inject` 注解与 `@Inject` 无参构造逐字不变，Dagger 对
`final` 类的 `@Inject` 构造仍可生成 binding。

`HeroSkillChaseService` 原在 `cross_scope_dependency_allowlist.txt` 登记
refs=4（`BattleCombatAppService` / `BattleUnitTickSystem` 各 field+ctor），
只读化后按 `READONLY_TARGET_REGISTERED` 从基线销项（46 → 45）；
销项后 6 个引用由只读豁免覆盖，SHALL NOT 以抬高计数放行。

### D2 三处持有者改构造器注入

- `HeroAutoAttackService`（`InBattleService`）的 `@Inject` 构造接收
  `HeroSkillChaseService`，字段 `heroSkillChaseService` 承接
  `canStartSkillNow` 判定，后续 `HeroAiStateService.enterUseSkill` 分支逐字不变。
- `BattleMapNpcManager`（`InBattleService`）的 `@Inject` 构造加
  `GridNavMapFactory` 参数，`navMapManager == null` 的兜底分支改为
  `gridNavMapFactory.createDefaultBattleMap()`，`Space.setNavMap` 与日志不变。
- `BattleUnitSpaceLookupImpl`（`InBattleService`）删掉
  `static final GridNavMap DEFAULT_NAV_MAP = new GridNavMapFactory()...`，
  `@Inject` 构造接收 `GridNavMapFactory` 并创建实例字段 `defaultNavMap`；
  `getNavMap()` 的 null 兜底语义不变，静态进程级默认值退场。

生产与测试调用点按新签名适配；`src/test` 不在第 18 步判定面。
三处都是 `@BattleScope` 对象图内解析，未新增 `RUNTIME_OWNER_CREATIONS`
（仍 22 条）或 `NAMED_ASSEMBLY_FACTORIES`（仍 4 条）。

### D3 门禁口径

- 第 14 步：新增 6 个跨族引用（3 处 field+ctor），目标均只读豁免；
  `HeroSkillChaseService` 销项后 `refs=159 / targets=55 / allowlist=45 /
  violations=0`。
- 第 18 步：hits 与 allowlist 同降 3 条（23 → 20），无 `UNDECLARED_DI_NEW` /
  `STALE`，具名真红与 S19 计数锁（22）零改动。
- 第 4 步：无新增 `inject@` 构造点，`di_contract_allowlist.txt` 仍为空。
- 编译期图由 `mvnw.cmd -pl scene-server -am test-compile` 的 Dagger 注解处理器
  校验新构造参数可解析；相关定向测试类通过。

### D4 后续路径

剩余 20 条 = scene 19 + gate 1。`GoodsSlotTable|HeroGoodsSlotService` 因目标
有 `public void setGoodsSlot` 不能只读化，SHALL 按「静态化无状态规则服务 /
调用链迁移」另批论证；`GameUnitQueryService` 6 条静态兜底与
`BattleUnitMovementService|AStarPathFinder` 互相牵连，需一并做调用链迁移；
`RobotBtUtil` 2 条、`DamageEffect|DamageService`、D 类跨族 2 条与
assembly 8 条按既有子批形态收口。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：跨族目标结构上只读、注入方向单向、
两份基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
三个 `@Inject` 构造签名变化属 P1 结构变更，发布走停服更新，不作 hotfix patch。
