# add-user-to-sight-call Specification

## Purpose

约定 Java 侧调用 `addUserToSight` 的时机，对齐 C++ `CSSBattle::AddISSUserToSight` 的调用点：玩家进入战场、玩家断线重连、OB 观众加入战场。

## Requirements


### Requirement: Call addUserToSight when player enters battle
系统SHALL在玩家进入战场时调用 `addUserToSight(playerGuid, camp, false)`，将对齐 C++ `CSSBattle::AddISSUserToSight` 调用点 1（SSBattle.cpp:433）。当玩家成功加入战场后，系统SHALL立即调用 `addUserToSight` 将玩家添加到对应阵营的视野中。

#### Scenario: Player enters battle with valid camp
- **WHEN** 玩家成功进入战场且阵营有效
- **THEN** 系统调用 `addUserToSight(playerGuid, camp, false)`

#### Scenario: Player enters battle with null camp
- **WHEN** 玩家成功进入战场但阵营为 `null`
- **THEN** 系统不调用 `addUserToSight`（方法内部会处理 null 情况）

### Requirement: Call addUserToSight when player reconnects
系统SHALL在玩家重连时调用 `addUserToSight(playerGuid, camp, false)`，将对齐 C++ `CSSBattle::AddISSUserToSight` 调用点 2（SSBattle.cpp:902）。当玩家重连成功后，系统SHALL立即调用 `addUserToSight` 将玩家重新添加到对应阵营的视野中。

#### Scenario: Player reconnects with valid camp
- **WHEN** 玩家成功重连且阵营有效
- **THEN** 系统调用 `addUserToSight(playerGuid, camp, false)`

#### Scenario: Player reconnects with null camp
- **WHEN** 玩家成功重连但阵营为 `null`
- **THEN** 系统不调用 `addUserToSight`（方法内部会处理 null 情况）

### Requirement: Call addUserToSight when OB observer enters battle
系统SHALL在 OB 观众进入战场时调用 `addUserToSight(playerGuid, GameObjectCamp.ALL_PEACE, true)`，将对齐 C++ `CSSBattle::AddISSUserToSight` 调用点 3（SSBattle_Func.cpp:213）。当 OB 观众成功进入战场后，系统SHALL立即调用 `addUserToSight` 将 OB 观众添加到 OB 视野中。

#### Scenario: OB observer enters battle
- **WHEN** OB 观众成功进入战场
- **THEN** 系统调用 `addUserToSight(playerGuid, GameObjectCamp.ALL_PEACE, true)`

#### Scenario: Non-OB player enters battle
- **WHEN** 非 OB 玩家进入战场
- **THEN** 系统调用 `addUserToSight(playerGuid, camp, false)`（不使用 OB 视野）
