# Tasks（S-6 第六批）

- [x] 1.1 实证 `ProcessAStarPathResultWriteDao` / `AStarPathFinder` 的调用链、
  `@BattleScope` 与 Process 族共用形态、第 14 步 `readonly-snapshot` 与第 18 步单轨约束。
- [x] 1.2 两个类改实例方法，7 处 `create` 调用与内部 helper 改实例形式。
- [x] 1.3 `BattleUnitMovementService` 经 `@Inject` 构造注入 `AStarPathFinder`，
  4 处测试创建点补参数，销 2 条第 19 步基线。
- [x] 1.4 全 19 步 / 全库测试 / `openspec validate` 通过。
