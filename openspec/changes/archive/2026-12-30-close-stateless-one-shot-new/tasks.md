# Tasks（里程碑 B / M2-5 第二十个子批）

- [x] 1.1 逐条复核两处被构造类的字段与方法形态，确认无实例状态依赖、
  `HeroGoodsSlotService` 不可按 J10 只读化（design Context）。
- [x] 1.2 `HeroGoodsSlotService` 9 个方法静态化，
  `GoodsSlotTable` 与 6 个测试文件 18 处调用点改静态调用。
- [x] 1.3 `AStarPathFinder` 8 个方法静态化，
  `BattleUnitMovementService` 删 `A_STAR` 字段并改静态调用；
  `NavigationService` 注入形态零改动。
- [x] 1.4 基线销 2 条（13 → 11），第 4 / 14 / 18 步实测绿。
- [x] 1.5 主 spec 新增 S35 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。
