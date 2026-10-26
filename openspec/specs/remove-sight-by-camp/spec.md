# remove-sight-by-camp Specification

## Purpose

约定 `removeSightByCamp(GameObjectCamp camp)` 的行为：移除指定阵营的视野（从 `CssSightMgr` 删除视野对象并清掉 `campToSight` 中的引用），对齐 C++ `CSSBattle::RemoveSightByCamp(EGameObjectCamp eCamp)`，用于玩家离开战场或战斗结束时释放资源。

## Requirements

### Requirement: Remove sight by camp
系统SHALL提供 `removeSightByCamp(GameObjectCamp camp)` 方法，用于移除指定阵营的视野。当阵营视野存在时，系统SHALL从 `CssSightMgr` 中删除视野对象，并从 `campToSight` Map中移除引用。当阵营视野不存在时，系统SHALL什么都不做（无操作）。当 `camp` 为 `null` 时，系统SHALL什么都不做（无操作）。

#### Scenario: Remove existing camp sight
- **WHEN** `removeSightByCamp` 被调用且指定阵营的视野存在
- **THEN** 系统从 `CssSightMgr` 中删除该视野，并从 `campToSight` Map中移除该条目

#### Scenario: Remove non-existing camp sight
- **WHEN** `removeSightByCamp` 被调用且指定阵营的视野不存在
- **THEN** 系统什么都不做（无异常，无操作）

#### Scenario: Remove sight with null camp
- **WHEN** `removeSightByCamp` 被调用且 `camp` 参数为 `null`
- **THEN** 系统什么都不做（无异常，无操作）
