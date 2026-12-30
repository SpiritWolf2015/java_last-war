# Design（同族兜底迁出与默认网格具名承载者论证）

## Context（实证）

第十四批的 design D3 实证了第 14 步 J10 只减不增基线会阻断「`InBattle*` 持有者
注入 `Process*` 字段 / 构造参数」。本批先按 `check_cross_scope_dependency.py` 的
`collect_infos` / `family_of` / `readonly_reasons` 对剩余 26 条逐条归类，得到可收口
形态的判据：持有者与目标同契约族、持有者无契约族、或目标为发布后只读时，
改注入 / 迁出 SHALL NOT 新增跨族引用。据此选 3 条：

| 构造边 | 持有者族 / 目标族 | 判定 |
|---|---|---|
| `SkillManager\|SkillConfigManager` | Process / Process | 4 参构造的 `skillConfig != null ? skillConfig : new ...` 兜底，2 参兼容构造传 null |
| `PassiveSkillManager\|PassiveSkillConfigManager` | Process / Process | 构造器经 `BattleConfigLookup` 取注入的配置表，null 时兜底 `new` |
| `GridNavMapFactory\|GridNavMap` | Process / Process（目标发布后只读） | 具名工厂按固定参数创建默认网格，SHALL 按 S19 论证 |

## Decisions

### D1 两处无容器兜底 `new` 改由调用方提供配置表

- `SkillManager` 删除「2 参构造委托 4 参并传 null」的兼容形态，4 参构造改为
  `this.skillConfig = skillConfig`；字段注释同步订正为「由构造时传入」。
  `UnitRegistry.registerUnit` 的 4 参调用逐字不变（本就传图内 `skillConfig`）；
  5 个单测调用点改按 4 参显式传 `new SkillConfigManager()`，
  `src/test` 不在第 18 步判定面，空配置表语义不变。
- `PassiveSkillManager` 构造去掉 `injected != null ? injected : new ...` 兜底，
  `this.cfgMgr = injected`；生产链由图注入 `BattleConfigLookup`，
  测试夹具经 mock 的 `getPassiveSkillConfig()` 提供真实配置表，
  `PassiveSkillRangeTypeFilterTest` 的源码形态断言（三个 null 兜底分支）不受影响。

两处都是 `ProcessService` 持有 `ProcessService` / `ProcessDao` 的同族依赖，
不新增第 14 步跨族字段 / 构造参数引用，`cross_scope_dependency_allowlist.txt`
零改动。

### D2 `GridNavMapFactory|GridNavMap` 按 S19 四条判据论证

1. **承载者是工厂并按明确主键创建**：`GridNavMapFactory` 是 `@Inject` 图构造的
   `ProcessService` 具名工厂，唯一入口 `createDefaultBattleMap()` 按
   `AStarConsts.FALLBACK_*` 固定参数构造默认地图（主键为默认兜底地图 id=0）。
2. **运行期动态实例**：`GridNavMap implements ProcessDao`，是每地图 / 每场战斗
   一份的只读导航网格，`final` 类、发布后只读，与
   `MapFileNavMapLoader|GridNavMap`（按 mapId 从 `<mapId>.map` 派生）同源。
3. **不是图对象的第二套实例**：`GridNavMap` 无 `@Singleton` / `@BattleScope`，
   未交编译期图，不存在图内同类 binding。
4. **不是 S14 角色专属运行期值**：默认网格是全局兜底网格，与角色名 /
   共享事件循环组那类 `@BindsInstance` 值无关。

因此 SHALL 按 S19 逐批论证增补 `RUNTIME_OWNER_CREATIONS`（21 → 22），
同步 `RUNTIME_OWNER_LIMITED_GREEN` 真红与 `DiSingleTrackContractTest` S19 计数锁，
SHALL NOT 扩成可扩充豁免清单；对应基线条目销项。
`BattleMapNpcManager|GridNavMapFactory` 与
`BattleUnitSpaceLookupImpl|GridNavMapFactory` 两条（D 类跨族工厂兜底）本批不动。

### D3 门禁口径

- 第 4 步：`collect_points()` 无新增构造点，`di_contract_allowlist.txt` 仍为空。
- 第 14 步：删除 `SkillManager` 2 参构造同时少了一个 `GameUnit` 跨族构造参数引用，
  `cross_scope_dependency_allowlist.txt` 的 `GameUnit` 计数按 `STALE_COUNTS`
  同步下调 12 → 11（基线计数只减不增），refs=154 / targets=54 /
  allowlist=46 / violations=0 保持绿。
- 第 18 步：hits 与 allowlist 同降 3 条（26 → 23），无 `UNDECLARED_DI_NEW` / `STALE`；
  `NAMED_ASSEMBLY_FACTORIES` 仍 4 条，具名例外计数锁与真红由 21 同步到 22。
- 编译期图与定向测试由 `mvnw.cmd -pl common,scene-server test` 校验；
  `check_di_single_track.py --self-test` 的具名真红保持绿。

### D4 后续路径

剩余 23 条 = scene 22 + gate 1。B 类 `GameUnitQueryService` 的 6 条静态兜底分支与
`BattleUnitMovementService|AStarPathFinder` 互相牵连，SHALL 一并做调用链迁移
到 `BattleUnitAccessFallbackService` 的图注入能力域；
`RobotBtUtil` 2 条需先改行为树节点的配置表获取链；
`DamageEffect|DamageService` 需经访问回退服务逐级下传；
D 类跨族 4 条与 assembly 8 条按既有子批形态收口，
SHALL NOT 靠新增跨族字段 / 构造参数绕过 J10。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：配置表由调用方 / 图提供、工厂只承担按主键创建、
基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
`SkillManager` 2 参构造删除属 P1 结构变更，发布走停服更新，不作 hotfix patch。
