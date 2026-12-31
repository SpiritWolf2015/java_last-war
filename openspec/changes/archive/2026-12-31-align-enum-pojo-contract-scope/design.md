# Design（契约作用域对齐首批）

## Context（实证）

第 3 步基线 22 条，21 条 `declared=battle measured=process`、
1 条 `declared=process measured=battle`（`PassiveSkillManager`）。
`scope_of()` 对 scene-server 按 `BATTLE_PKGS` 判 battle，其余包判 process；
`contract_scope_check()` 对相对 `origin/main` 有变更且无 `adapter` 标记的条目
报 `CONTRACT_SCOPE_CHANGED`，因此改动与销项 SHALL 同一批完成。

三道连锁门禁的内存模拟（按 `check_cross_scope_dependency.py` 的
`collect_infos` / `cross_refs` / `evaluate`，逐个把契约族改为目标作用域）：
- 10 个类改契约声明后第 14 步零新增违规；
- 但第 17 步 `check_cross_family_pojo_access.py` 是**纯全量硬门禁**（无基线），
  `InBattle` controller/service 对 `ProcessPojo` 接收者调用 getter 即报 X3。
  先例 `align-message-handler-manager-scope` 也实证：改契约族前必须先把跨族
  引用经无契约窄接口收口。

对 10 个候选实际落地 9 个后，第 17 步报 8 文件 32 处 X3/X1：
`HeroAttribute`(5)、`BattleFinishRulesService`(1)、`NavigationService`(1)、
`CampRelationService`(2)、`GameObjectService`(18)、`RobotPathRuntimeService`(1)、
`SightSystem`(3)、`BattleValueFactoryDao`(X1, 1)。
按「回退单个类后违规数下降」的贡献度与贪心分析：
`GameObject`(-18)、`GameObjectCamp`(-7)、`AttributeType`(-5)、
`AStarPathResult`(-2) 是违规源；其余 4 类回退对违规数零影响。

P3 判据另排除 `WorldPoint`（record 无 Lombok 注解，改 `ProcessPojo` 会报
「源码 SHALL 用 Lombok 生成访问器」），本批不动。

## Decisions

### D1 只对齐 5 个零 X3 影响的纯数据载体

`TriBlockDir`（enum 无 Lombok）、`GameObjectType` / `GameUnitType` / `GoodsType`
（`@Getter` enum）、`InventoryItem`（`@Getter @Setter` 纯 DTO）由
`InBattlePojo` 改为 `ProcessPojo`，只改 import 与 `implements`。
这些类结构上只读或未被 InBattle 层以异族 pojo 调用方法，
符合 P3（enum 豁免 / Lombok 贫血）与 X3。

### D2 销 5 条第 3 步基线并同步语义锁

`thread_ownership_contract_scope_allowlist.txt` 22 → 17；
`MessageHandlerManagerScopeContractTest.s1_contractShallMatchScopeAndBaselinesShrunk`
的 `countLines(cs) == 22` 同步到 17（逐批计数锁形态，真红拒绝回退）。
4 个回退类的基线条目按原文字与 `adapter` 标记重建，条目只减不增未被绕过。

### D3 三道门禁口径

- 第 3 步 `declared=398 allowlist=17 violations=0`；
- 第 14 步 `refs=162 targets=55 allowlist=34 violations=0`：
  `refs` 上升 3 全部来自 5 个已只读、未登记目标的同族引用转为跨族引用，
  由 `evaluate()` 对 `readonly == []` 目标的豁免覆盖，
  SHALL NOT 以抬高基线计数放行；
- 第 15 步 P3、第 17 步 X1/X2/X3 零违规；
  第 4 / 11 / 13 / 16 / 18 步计数零变化，全 18 步 exit=0。

### D4 后续路径（如实留档）

`GameObject` / `GameObjectCamp` / `AttributeType` / `AStarPathResult` 要对齐
契约声明，SHALL 先把 8 个文件的 32 处 X3/X1 调用收口到同族 dao / 窄接口，
再按本批形态销项；`WorldPoint` 需先论证 P3 对 record 的形态。
`PassiveSkillManager`（反方向错位）改契约会让
`PassiveSkillConfigManager` 触发 `REFS_INCREASE`，留专门子批。
SHALL NOT 靠扩 `cross_family_pojo_access_allowlist.txt` 或改判据放行。

### D5 实施结论（实测）

- 第 3 步 `declared=398 allowlist=17 violations=0`；第 14 步
  `refs=162 targets=55 allowlist=34 violations=0`；第 15 / 17 步零违规，
  全 18 步 exit=0，`openspec validate --changes --strict` / `--specs` 通过。
- 两处语义锁随形态同步：
  `MessageHandlerManagerScopeContractTest` 的契约作用域基线计数锁 22 → 17；
  `BattleLayerContractTest` 的 B / C1 / C2 三档清单移除 4 个已对齐类
  （档位 DisplayName 同步订正为 7 / 3 / 2），并新增
  `alignedProcessPojoClassesShallBeClean` 锁定 5 个类
  `ProcessPojo.class.isAssignableFrom(...)`、零手写方法、未登记，锁强度不放宽。
- 实验中 9 个类全量对齐时第 17 步报 8 文件 32 处 X3/X1，
  按贡献度贪心回退 4 个类后归零；这些回退不是放弃，而是按
  「先可达、后删兜底」把调用方收口留到后续子批（D4）。
- 全库 `mvnw.cmd -q test` exit=0；5 个 `.proto` 与只读外部源码零改动。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：契约族与包路径作用域一致、依赖方向不变、
无新文件主体、语义锁计数同步。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。
