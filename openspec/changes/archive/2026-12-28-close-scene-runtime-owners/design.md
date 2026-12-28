# Design（场景侧运行期属主逐类论证）

## Context（实证）

第 18 步基线剩 56 条时，runtime-owner 26 条（scene 25 + central 1）全部逐条读取
构造点上下文、被构造类的契约声明与作用域注解，按里程碑 design D1
「运行期动态实例 SHALL 由具名承载者（dao / 图入口）按主键创建，以
`RUNTIME_OWNER_CREATION` 具名例外登记」判定。

判定依据（四条，任一不满足即不属合法具名承载者）：
1. 承载者是 dao / 图入口 / 工厂，且按明确主键（objGuid / mapId / sessionId）创建；
2. 被构造实例是运行期动态实例（每单位 / 每地图 / 每会话 / 每模块 owner 通道），
   不是进程级单例或 `@BattleScope` 图对象；
3. 不是 `@Singleton` / `@BattleScope` 类的第二套实例（M2-3a 配置表子图化、
   `2026-12-16-battle-single-track-di` 单轨目标态已把它们交给编译期图）；
4. 不是 S14 要求 `@BindsInstance` 的角色专属运行期值。

## Decisions

### D1 A 类：具名承载者按主键创建（本批增补 3 条）

| 构造边 | 承载者与主键 | 依据 |
|---|---|---|
| `UnitRegistry\|SkillManager` | `registerUnit(GameUnit)` 按 `objGuid` 写入 `unitSkillManagers` | `UnitRegistry` 是 `InBattleService` 状态仓储；每单位一份技能管理器 |
| `UnitRegistry\|StatusEffectManager` | 同上，按 `objGuid` 写入 `unitStatusEffectManagers` | 每单位一份状态效果管理器 |
| `MapFileNavMapLoader\|GridNavMap` | `tryLoad(int mapId)` → `loadFromFile(mapId, Path)` → `new GridNavMap(...)` | 按地图主键从 `<mapId>.map` 文件派生网格，发布后只读 |

三者满足全部四条依据，SHALL 按 S19 逐批论证增补进 `RUNTIME_OWNER_CREATIONS`
（17 → 20），并同步计数锁与具名真红；对应基线条目销项。

### D2 B 类：`@Singleton` / `@BattleScope` 类的兜底 new（10 条，SHALL 改注入）

`RobotBtUtil` 2 条（`SkillConfigManager` / `UnitConfigManager` 均为 `@Singleton`）、
`GameUnitQueryService` 6 条（`@BattleScope` 的 `BattleUnit*Service` / `Npc*Service` /
`UnitCapabilityProvider`）、`PassiveSkillManager|PassiveSkillConfigManager`、
`SkillManager|SkillConfigManager` 均为 `session != null ? session.getXxx() : new Xxx()`
形态的无容器兜底。M2-3a 已把配置管理器纳入编译期子图，`@BattleScope` 类
由每战斗对象图构造，手写 new 是明确的第二套实例，违反判据 2、3，
SHALL NOT 登记例外；后续子批按「去掉兜底分支、改由图注入 / 单测显式提供」收口。

### D3 C 类：无状态服务 / 算法对象的一次性 new（7 条，SHALL 改注入或按 A9 判定）

`HeroAutoAttackService|HeroSkillChaseService`、`GoodsSlotTable|HeroGoodsSlotService`
（`new Xxx().method(...)` 一次性调用）、`DamageEffect|DamageService`（字段初始化）、
`NavigationService|AStarPathFinder`（`@Inject` 构造委托）、
`BattleUnitMovementService|AStarPathFinder`（`static final`）、
`SceneFunctionSwitchManager|SceneFunctionSwitchManager`（`allEnabled()` 注释明确
「生产链 SHALL NOT 调用本方法」）、`BattleAchievementFacade|AchievementManager`
（central，字段初始化）。这些既非按主键创建，也属已由图构造的契约类，
违反判据 1、3；后续子批逐类改注入或按 A9 死代码清理。

### D4 D 类：构造期子对象 / 工厂兜底（6 条，SHALL 改图构造或另批论证）

`SightSystem|SightNotifyService`、`BattlePlayerRuntimeService|PlayerRegistry`
（每战斗实例的构造期子对象，应由 `@BattleScope` 图构造）、
`BattleMapNpcManager|GridNavMapFactory`、`BattleUnitSpaceLookupImpl|GridNavMapFactory`、
`NavMapManager|GridNavMapFactory`（`navMapManager == null` / `static final` /
构造期默认网格兜底）、`NavMapManager|MapFileNavMapLoader`（字段初始化）。
不满足判据 1（无主键），SHALL NOT 混入例外集合。

### D5 风险与执行点

- 本批不改任何 Java 生产代码，仅增补有限例外集合并同步计数锁；
  A 类 3 条经逐条实证，SHALL NOT 扩成可扩充豁免清单。
- 每次增补 SHALL 同步 `DiSingleTrackContractTest` S19 计数锁与
  `RUNTIME_OWNER_LIMITED_GREEN` 真红，未同步追加仍 FAIL。
- B/C/D 三类的逐条清单是本 design 的结论，后续子批 SHALL 按此逐类收口，
  SHALL NOT 靠扩例外集合绕过。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足；不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码。
