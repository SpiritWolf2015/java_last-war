# Proposal

## Why

里程碑 S-2 第二批：按「每类实证 Dagger scope / 跨族引用 / 创建处可达性，再改代码」
的分批形态，销 12 条基线（87 → 75，795 → 761 方法）。先尝试全量一次性改造，
实证发现会级联触发 Dagger `IncompatiblyScopedBindings` / `MissingBinding`、
构造器参数不匹配与第 14 步跨族引用增量，故回退并按里程碑分批推进。

## What Changes

- 9 个零调用点类的 static 方法改实例方法（`GoodsTypeService`、
  `NavMapSnapshotService`、`PositionService`、`BattleFinishProtectConfig`、
  `BattlePhaseDurationConfig`、`GridNavMap`、`ProcessNavMapSnapshotQueryDao`、
  `ProcessVector3QueryDao`、`HeroOwnershipService`）；恢复被误改的
  `static final` 常量。
- 3 个有调用点类改实例方法 + `@Inject` 构造注入：`HeroAiStateService`
  （15 方法）、`RobotServerConfigFactoryDao`、`AiRobotIdentityFactoryDao`；
  调用方与测试夹具同步补构造参数。
- 语义锁 `LayerHygieneContractTest.s3_heroPilotShallBeLanded` 由
  「15 个静态纯函数」改为「15 个实例方法且零 static」；
  `RobotClientProperties` 的字段初始化器改为构造器内用注入 dao 创建，
  避免 final 字段未初始化与运行期 NPE。

## Impact

- 第 19 步 `files=75 methods=761 allowlist=75 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
