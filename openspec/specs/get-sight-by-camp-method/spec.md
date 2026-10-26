# get-sight-by-camp-method Specification

## Purpose

在 `SightSystem` 提供 `getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)`，严格对齐 C++ `CSSBattle::GetSightByCamp` 的方法签名与功能：按阵营获取已有 `CssSight`，或在 `ifAutoBuild` 为真时自动创建。

## Requirements


### Requirement: 根据阵营获取或创建 CssSight

系统 SHALL 提供 `getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)` 方法，严格对齐 C++ `CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild, bool bIfOBSight)` 的方法签名和功能。

#### Scenario: 阵营视野存在时返回该阵营视野
- **WHEN** 调用 `getSightByCamp(camp, ifAutoBuild, ifOBSight)` 且 `campToSight` 中存在该阵营的 `CssSight`
- **THEN** 返回对应的 `CssSight` 实例

#### Scenario: 阵营视野不存在且 ifAutoBuild=true 时自动创建新阵营视野
- **WHEN** 调用 `getSightByCamp(camp, true, ifOBSight)` 且 `campToSight` 中不存在该阵营的 `CssSight` 且 `camp` 不是 `GameObjectCamp.ALL_PEACE`
- **THEN** 创建新的 `CssSight` 实例，设置 `campSight=true` 和 `camp=camp`，将其放入 `campToSight` 中，并返回该实例

#### Scenario: 阵营视野不存在且 ifAutoBuild=false 时返回 null
- **WHEN** 调用 `getSightByCamp(camp, false, ifOBSight)` 且 `campToSight` 中不存在该阵营的 `CssSight`
- **THEN** 返回 `null`

#### Scenario: ifOBSight=true 时设置返回的 CssSight 类型为 OB
- **WHEN** 调用 `getSightByCamp(camp, ifAutoBuild, true)` 且返回的 `CssSight` 不为 `null`
- **THEN** 设置该 `CssSight` 的 `sightType` 为 `SightType.OB`

#### Scenario: 阵营为 ALL_PEACE 时不自动创建阵营视野
- **WHEN** 调用 `getSightByCamp(GameObjectCamp.ALL_PEACE, true, ifOBSight)`
- **THEN** 不创建新的 `CssSight` 实例，返回 `null`

#### Scenario: 阵营为 null 时返回 null
- **WHEN** 调用 `getSightByCamp(null, ifAutoBuild, ifOBSight)`
- **THEN** 返回 `null`
