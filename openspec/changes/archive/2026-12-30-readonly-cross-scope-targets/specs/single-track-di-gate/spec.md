# Spec Delta

## ADDED Requirements

### Requirement: 跨族注入目标 SHALL 先按 J10 只读化再注入

`HeroSkillChaseService` 与 `GridNavMapFactory` SHALL 为 `final` 类、无字段与无写入方法，`HeroAutoAttackService` / `BattleMapNpcManager` / `BattleUnitSpaceLookupImpl` 的 `@Inject` 构造 SHALL 直接接收它们，SHALL NOT 保留手写 `new`。只读化后 `HeroSkillChaseService` SHALL 从 `cross_scope_dependency_allowlist.txt` 销项（46 → 45），未登记的只读目标由第 14 步豁免覆盖；有 `public void setGoodsSlot` 的 `HeroGoodsSlotService` SHALL NOT 以只读化冒充。

#### Scenario: S31 只读目标注入 SHALL 可回归

- **WHEN** 运行第 14 / 18 步门禁并恢复任一处手写 `new`，或把只读目标改回非 final 类 / 追加写入方法
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW`、`UNDECLARED_CROSS_SCOPE_TARGET` 或 `READONLY_TARGET_REGISTERED` 并 FAIL，只读化与图注入恢复后 GREEN
