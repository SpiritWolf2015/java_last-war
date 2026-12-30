# close-stateless-one-shot-new（里程碑 B / M2-5 第二十个子批）

`HeroGoodsSlotService` 与 `AStarPathFinder` 全部方法静态化，
`GoodsSlotTable` / `BattleUnitMovementService` 去掉一次性 `new`；
单轨基线 13 → 11，逐条论证见 design.md。
