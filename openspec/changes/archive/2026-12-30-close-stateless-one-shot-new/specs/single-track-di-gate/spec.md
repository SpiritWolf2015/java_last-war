# Spec Delta

## ADDED Requirements

### Requirement: 无状态规则 / 算法服务的一次性 new SHALL 归一为静态调用

`HeroGoodsSlotService` 与 `AStarPathFinder` SHALL 以静态方法承载全部规则 / 算法入口，`GoodsSlotTable` 与 `BattleUnitMovementService` SHALL NOT 为其手写 `new` 或持有实例字段；有 `public void setGoodsSlot` 的目标 SHALL NOT 以 J10 只读化冒充。`NavigationService` 的图注入形态与 `GameUnitQueryService` 的兜底构造链 SHALL 保持零改动，两条 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`。

#### Scenario: S35 静态归一 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处一次性 `new`，或把静态方法改回实例方法后不注入
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，静态调用恢复后 GREEN
