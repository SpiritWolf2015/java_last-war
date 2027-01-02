# Design（PassiveSkillManager 契约对齐与连锁收口）

## Context（实证）

J10-7 后第 14 步 `refs=198 targets=63 allowlist=26 violations=0`，第 3 步
`declared=404 allowlist=12`，全 19 步 exit=0。

临时把 `PassiveSkillManager` 由 `ProcessService` 改为 `InBattleService` 实测连锁：

| 步骤 | 结果 |
|---|---|
| 第 3 步 | `stale=1`（销项即可） |
| 第 14 步 | `STALE_COUNTS GameUnitQueryService 3→1`、`REFS_INCREASE PassiveSkillConfigManager 2→3`、`UNDECLARED_CROSS_SCOPE_TARGET ProcessGameUnitQueryDao refs=2`、`STALE PassiveSkillManager` |
| 第 4 / 11 / 15 / 16 / 17 / 18 / 19 步 | 零违规 |

连锁根因（按 `cross_refs()` 明细）：
1. `PassiveSkillManager` 的 `GameUnitQueryService` 字段是零使用死字段，
   另在 `BattleAiNodeDeps` / `AiBehaviorService` 有 2 条同族跨族引用；
2. `ProcessGameUnitQueryDao` 的字段 / 构造参数在家族切到 InBattle 后变成跨族，
   而该 dao 已实现 `ProcessGameUnitQueryAccess`（`BattleCapabilityModule` 有绑定）；
3. `cfgMgr`（`PassiveSkillConfigManager`）字段在家族切换后变成第 3 条跨族引用，
   该字段只用于 `addPassiveSkill` 的一次 `getConfig`，可由 `configLookup` 局部取值替代。

内存模拟（三项收口 + 家族对齐）：`refs=191 targets=61`，只产
`STALE GameUnitQueryService` / `STALE PassiveSkillManager`，无新增违规。

## Decisions

### D1 复用既有窄接口，不新造接口主体

`GameUnitQueryAccess` 已由 `GameUnitQueryService` 实现且在
`BattleCapabilityModule` 绑定；`AiBehaviorService` 只用 6 个方法，其中
`getMovementAccess` / `getBehaviorAccess` 未登记在接口里，按实际调用面补这 2 个
方法签名（实现类已有同名 public 方法），其余方法签名与实现逐字一致。
`ProcessGameUnitQueryAccess` 同样由 `ProcessGameUnitQueryDao` 实现并已绑定。

### D2 删死字段、局部取值、契约对齐同批完成

- `PassiveSkillManager`：删 `gameUnitQueryService` 字段 / 构造参数 / 赋值，
  `processGameUnitQueryDao` 改窄接口，`cfgMgr` 字段与装配期赋值删除，
  `addPassiveSkill` 从 `configLookup` 局部取 `PassiveSkillConfigManager`
  并保留 null 兜底；`implements` 对齐 `InBattleService`。
- `AiBehaviorService` 字段改 `GameUnitQueryAccess`；`BattleAiNodeDeps` 的
  `@Getter` 字段与 `@Inject` 构造参数保持 `GameUnitQueryService` 具体类型
  （15 个机器人行为树节点依赖该 getter 的具体返回类型，`BattleAiNodeDeps`
  与 `GameUnitQueryService` 同属 InBattle 族，不构成跨族引用），
  Dagger binding 不变，方法体逐字不变。
- 4 处测试构造点同步去掉多余实参；`GameUnitTest` 的
  `RecordingPassiveSkillManager extends PassiveSkillManager` 继承契约不受影响。

### D2b dao 参数不得依赖上层契约

契约对齐后 `PassiveSkillManager` 成为 `InBattleService`，
`BattleLayerContractTest.daoDoesNotDependOnUpperLayers` 实测拦下
`GoodsSlotTable`（`InBattleDao`）两个以 `PassiveSkillManager` 为参数的方法
（`mountPassiveSkills` / `unmountPassiveSkill`）。本批补
`PassiveSkillMountAccess` 无契约窄接口（2 个方法），由 `PassiveSkillManager`
`implements`，两个 dao 方法参数改窄接口；调用方传入的具体实例自动向上转型，
方法体逐字不变。SHALL NOT 放宽语义锁或把 service 参数改成 `Object` 绕过。

### D3 两项基线同批销项与语义锁

`cross_scope_dependency_allowlist.txt` 26 → 24（销 `GameUnitQueryService`、
`PassiveSkillManager`）；`thread_ownership_contract_scope_allowlist.txt` 12 → 11；
`MessageHandlerManagerScopeContractTest` 计数锁 12 → 11。
销项后第 14 步 `refs=191 targets=61 allowlist=24 violations=0`、
第 3 步 `declared=404 allowlist=11`；主 spec 新增 S17。

### D4 门禁口径

第 4 步 `points=397 compliant=310`、第 13 步 8 条、
第 15 / 16 / 17 / 18 / 19 步计数零变化，全 19 步 exit=0；
全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 临时对齐契约后逐项复验第 3 / 4 / 11 / 14 / 15 / 16 / 17 / 18 / 19 步连锁；
  第 9 步 `BattleLayerContractTest.daoDoesNotDependOnUpperLayers` 拦下
  `GoodsSlotTable` 两个 service 参数，补 `PassiveSkillMountAccess` 后
  `-Dtest=*ContractTest` exit=0，未放宽语义锁。
- 首轮编译暴露 15 个机器人行为树节点依赖 `BattleAiNodeDeps.getGameUnitQueryService()`
  的具体返回类型，故保留 `BattleAiNodeDeps` 具体字段（同族不构成跨族引用），
  只把 `AiBehaviorService` 字段改窄接口，复验 `test-compile` exit=0。
- 全 19 步 exit=0：第 3 步 `declared=404 allowlist=11`、
  第 4 步 `points=397 compliant=310`、
  第 14 步 `refs=191 targets=61 allowlist=24 violations=0`；
  全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict`
  与 `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S17，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：契约族与包路径作用域一致、依赖方向不变、
窄接口按调用面复用、无可写状态跨族共享。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。
