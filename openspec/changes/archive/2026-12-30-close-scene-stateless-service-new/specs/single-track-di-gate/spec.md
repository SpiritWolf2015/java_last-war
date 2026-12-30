# Spec Delta

## ADDED Requirements

### Requirement: 只读寻路器 SHALL 走图注入、测试专用静态工厂 SHALL 按 A9 迁出，且 SHALL NOT 新增跨族字段绕过 J10

`AStarPathFinder` SHALL 补 `@Inject` 无参构造并注入 `NavigationService`，`NavigationService` SHALL NOT 保留「5 参 `@Inject` 委托 6 参」的双构造形态；`SceneFunctionSwitchManager.allEnabled()` 作为生产链不得调用的测试专用静态工厂 SHALL 按 A9 迁到单测夹具。以新增跨契约族字段或构造参数消除手写 `new` 会触发第 14 步 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE`，SHALL NOT 追加只减不增基线条目、抬高计数或增补 `RUNTIME_OWNER_CREATIONS`（仍 21 条）。

#### Scenario: S28 寻路器图注入与测试夹具 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复委托构造里的 `new AStarPathFinder()`，或把测试专用静态工厂放回生产类
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，图注入与夹具迁出恢复后 GREEN

#### Scenario: S29 跨族注入绕过 SHALL 被第 14 步阻断

- **WHEN** 给 `HeroAutoAttackService` 注入 `HeroSkillChaseService`、给 `GoodsSlotTable` 注入 `HeroGoodsSlotService`
- **THEN** 第 14 步 SHALL 报 `VIOLATION REFS_INCREASE HeroSkillChaseService declared=4 measured=6` 与 `VIOLATION UNDECLARED_CROSS_SCOPE_TARGET HeroGoodsSlotService refs=2` 并 FAIL，回退后 GREEN
