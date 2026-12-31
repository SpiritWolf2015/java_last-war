# Proposal

## Why

里程碑 S-4 第四批：按「每批一类/几类、编译 + 门禁 + 测试验证后再销项」的形态，
专门收口查询 / 创建数据访问类的 static 方法，销 5 条基线
（73 → 68，711 → 705 方法）。

## What Changes

- 5 个 `Process*QueryDao` / `*WriteDao` / `*FactoryDao` 改实例方法 + `final` 类：
  `ProcessStatusTypeQueryDao`(1)、`ProcessWorldPointQueryDao`(2)、
  `ProcessWorldPointWriteDao`(1)、`NavMapSnapshotFactoryDao`(1)、
  `ProcessBattleStateQueryDao`(1)。
- 调用方经 `@Inject` 构造注入：`StatusEffectManager` / `UnitRegistry`、
  `BattleUnitBehaviorService`、`NavigationService`、`BattleUnitMovementService`、
  `NavMapManager`、`BattleService`；`BattleService` 无参兼容构造显式置 null。
- 夹具与语义锁同步：`StatusEffectManagerTest`、`RemoveUserFromSightCallTest`、
  `QuerySupport`、`NavigationServiceTest`、`BattleSessions`，
  `GuideGoHallContractTest` 的广播源码断言随实例调用改名。
- `final` 化使新增的跨族引用满足第 14 步 `readonly-snapshot` 豁免，
  SHALL NOT 抬高 `cross_scope_dependency_allowlist.txt` 计数。

## Impact

- 第 19 步 `files=68 methods=705 allowlist=68 violations=0`；
  第 14 步 `refs=178 targets=61 allowlist=34 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。

## 归档说明（2026-12-31）

- S-4：5 个查询数据访问类静态方法归位 DI 实例方法，基线 73 → 68。
- 实证要点：只挑「调用方有 `@Inject` 构造、调用点不在 static 上下文、
  创建点可控」的类逐类改造；`ProcessGameObjectQueryDao` /
  `ProcessNpcQueryDao` 等仍因调用方自身有 static 方法或互相静态调用
  留待后续子批，SHALL NOT 靠一次性全量改写绕过。
