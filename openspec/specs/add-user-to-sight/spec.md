# add-user-to-sight Specification

## Purpose

定义 `addUserToSight(long playerGuid, GameObjectCamp camp, boolean ifOBSight)` 的行为契约：把玩家作为观察者加入指定阵营视野，并**立即**检查所有视野对象、对可见对象发送 Appear 消息（对齐 C++ `CSSightMgr::AddWatcherAndCheck()`）；同时约定阵营视野不存在时自动创建，以及 `camp` 为 null / `playerGuid <= 0` 时的无操作语义。

## Requirements


### Requirement: Add user to camp sight
系统SHALL提供 `addUserToSight(long playerGuid, GameObjectCamp camp, boolean ifOBSight)` 方法，用于将玩家添加到指定阵营的视野中。当阵营视野存在时，系统SHALL将玩家添加为该视野的观察者，并**立即**检查所有视野对象，对在新观察者视野中的对象发送 Appear 消息（对齐 C++ `CSSightMgr::AddWatcherAndCheck` 的立即检查逻辑）。当阵营视野不存在时，系统SHALL自动创建阵营视野并将玩家添加为观察者（对齐C++ `bIfAutoBuild=TRUE`）。当 `camp` 为 `null` 时，系统SHALL什么都不做（无操作）。当 `playerGuid <= 0` 时，系统SHALL什么都不做（无操作）。

#### Scenario: Add user to existing camp sight and immediate check
- **WHEN** `addUserToSight` 被调用且指定阵营的视野存在
- **THEN** 系统将玩家添加为该视野的观察者，并立即检查所有视野对象，对在视野中的对象发送 Appear 消息

#### Scenario: Add user and auto-create camp sight with immediate check
- **WHEN** `addUserToSight` 被调用且指定阵营的视野不存在
- **THEN** 系统自动创建阵营视野，将玩家添加为该视野的观察者，并立即检查所有视野对象（视野中暂无对象，不发送 Appear 消息）

#### Scenario: Add user with null camp
- **WHEN** `addUserToSight` 被调用且 `camp` 参数为 `null`
- **THEN** 系统什么都不做（无异常，无操作）

#### Scenario: Add user with invalid playerGuid
- **WHEN** `addUserToSight` 被调用且 `playerGuid <= 0`
- **THEN** 系统什么都不做（无异常，无操作）

#### Scenario: Immediate Appear message for objects already in sight
- **WHEN** 调用 `addUserToSight` 时，已有对象在视野中
- **THEN** 系统立即发送 Appear 消息给新观察者（不等待下一帧 tick）
