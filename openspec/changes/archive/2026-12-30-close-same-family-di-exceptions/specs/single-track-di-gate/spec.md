# Spec Delta

## ADDED Requirements

### Requirement: 同族无容器兜底 SHALL 由调用方提供、默认网格工厂 SHALL 按 S19 登记

`SkillManager` SHALL NOT 保留「2 参构造委托 4 参并传 null」的兼容形态，4 参构造 SHALL 直接接收调用方提供的 `SkillConfigManager`；`PassiveSkillManager` 构造 SHALL NOT 在 `BattleConfigLookup` 取不到配置表时 `new PassiveSkillConfigManager()`。两者 SHALL NOT 新增跨契约族字段或构造参数。`GridNavMapFactory.createDefaultBattleMap()` 按固定兜底地图参数创建的只读 `GridNavMap` SHALL 登记为 `RUNTIME_OWNER_CREATIONS` 有限具名例外（21 → 22），并同步计数锁与具名真红。

#### Scenario: S30 同族兜底与默认网格承载者 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处兜底 `new`，或把默认网格工厂的构造边移出有限具名例外集合
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或语义锁计数锁 FAIL，调用方提供与具名例外恢复后 GREEN
