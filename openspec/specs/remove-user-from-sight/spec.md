# remove-user-from-sight Specification

## Purpose

定义 `removeUserFromSight(long playerGuid, GameObjectCamp camp)` 的行为契约：从指定阵营视野移除玩家观察者并清理 `watcherSightOverrides` 中的绑定关系，对齐 C++ `CSSBattle::RemoveISSUserToSight` / `CSSight::RemoveWatcher`；同时约定视野不存在、`camp` 为 null、`playerGuid <= 0` 时的无操作语义。

## Requirements


### Requirement: Remove user from camp sight
系统SHALL提供 `removeUserFromSight(long playerGuid, GameObjectCamp camp)` 方法，用于从指定阵营的视野中移除玩家观察者。当阵营视野存在时，系统SHALL将玩家从该视野的观察者列表中移除，并清理 `watcherSightOverrides` 中的玩家-视野绑定关系（对齐 C++ `CSSight::RemoveWatcher`）。当阵营视野不存在时，系统SHALL什么都不做（无操作）。当 `camp` 为 `null` 时，系统SHALL什么都不做（无操作）。当 `playerGuid <= 0` 时，系统SHALL什么都不做（无操作）。

#### Scenario: Remove user from existing camp sight
- **WHEN** `removeUserFromSight` 被调用且指定阵营的视野存在
- **THEN** 系统将玩家从该视野的观察者列表中移除，并清理 `watcherSightOverrides` 中的绑定关系

#### Scenario: Remove user when camp sight not exists
- **WHEN** `removeUserFromSight` 被调用且指定阵营的视野不存在
- **THEN** 系统什么都不做（无操作）

#### Scenario: Remove user with null camp
- **WHEN** `removeUserFromSight` 被调用且 `camp` 参数为 `null`
- **THEN** 系统什么都不做（无异常，无操作）

#### Scenario: Remove user with invalid playerGuid
- **WHEN** `removeUserFromSight` 被调用且 `playerGuid <= 0`
- **THEN** 系统什么都不做（无异常，无操作）
