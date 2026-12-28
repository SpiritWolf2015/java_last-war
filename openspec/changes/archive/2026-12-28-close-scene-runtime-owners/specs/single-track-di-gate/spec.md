# Spec Delta

## ADDED Requirements

### Requirement: 场景侧按主键创建的运行期实例 SHALL 由 dao / 工厂具名承载者构造并走有限例外

`UnitRegistry` 按 `objGuid` 创建的 `SkillManager` / `StatusEffectManager` 与 `MapFileNavMapLoader` 按 `mapId` 创建的 `GridNavMap` SHALL 由具名承载者按主键构造并登记为 `RUNTIME_OWNER_CREATIONS` 有限具名例外；`@Singleton` / `@BattleScope` 类的兜底 new、无状态服务的一次性 new 与构造期工厂兜底 SHALL NOT 混入该集合，逐类论证结论 SHALL 由子 change 的 `design.md` 沉淀。

#### Scenario: S23 场景侧具名承载者 SHALL 可回归

- **WHEN** 运行第 18 步门禁并向例外集合追加非按主键创建的兜底构造边
- **THEN** 语义锁计数锁与第 18 步 SHALL 同时 FAIL
