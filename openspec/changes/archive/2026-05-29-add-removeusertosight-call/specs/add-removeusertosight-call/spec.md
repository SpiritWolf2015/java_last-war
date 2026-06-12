## MODIFIED Requirements

### Requirement: Remove user from sight on player disconnect
系统SHALL在玩家断线时（`SightSystem.onPlayerDisconnected()`），调用 `removeUserFromSight(playerGuid, camp)` 清理玩家的视野观察者注册（对齐 C++ `OnUserOffline -> RemoveISSUserToSight`）。系统SHALL先从 `watcherSightOverrides` 或玩家英雄单位获取阵营信息，再调用 `removeUserFromSight()`。系统SHALL在调用 `removeUserFromSight()` 后，仍保留 `disconnectedWatchers.add()` 和 `clearWatcherVisibility()` 调用（Java 特有逻辑）。

#### Scenario: Remove user from sight when player disconnects
- **WHEN** `onPlayerDisconnected(playerGuid)` 被调用且玩家阵营信息存在
- **THEN** 系统调用 `removeUserFromSight(playerGuid, camp)` 清理视野观察者注册
- **AND** 系统仍将 `playerGuid` 添加到 `disconnectedWatchers`
- **AND** 系统仍调用 `clearWatcherVisibility(playerGuid, false)`

#### Scenario: Player camp not found on disconnect
- **WHEN** `onPlayerDisconnected(playerGuid)` 被调用但无法获取玩家阵营信息
- **THEN** 系统记录日志但不阻断流程
- **AND** 系统仍将 `playerGuid` 添加到 `disconnectedWatchers`

### Requirement: Remove user from sight before reconnect
系统SHALL在玩家重连时（`BattleSession.sendReconnectWorldSnapshots()`），调用 `addUserToSightForReconnect(playerGuid)` **之前**，先调用 `removeUserFromSight(playerGuid, camp)` 清理旧的视野注册（对齐 C++ `UserReconnectToBattleSS -> RemoveISSUserToSight`）。系统SHALL先从玩家英雄单位获取阵营信息，再调用 `removeUserFromSight()`。

#### Scenario: Remove old sight registration before reconnect
- **WHEN** `sendReconnectWorldSnapshots(playerGuid)` 被调用且玩家阵营信息存在
- **THEN** 系统先调用 `removeUserFromSight(playerGuid, camp)` 清理旧的视野注册
- **AND** 系统再调用 `addUserToSightForReconnect(playerGuid)` 重新添加视野注册

#### Scenario: Player camp not found before reconnect
- **WHEN** `sendReconnectWorldSnapshots(playerGuid)` 被调用但无法获取玩家阵营信息
- **THEN** 系统记录日志但不阻断流程
- **AND** 系统仍调用 `addUserToSightForReconnect(playerGuid)` 尝试重新添加

### Requirement: Remove all users from sight on battle destroy
系统SHALL在战场销毁时（`SightSystem.destroy()`），循环所有玩家调用 `removeUserFromSight(playerGuid, camp)` 清理视野观察者注册（对齐 C++ `KickoutAllUser -> RemoveISSUserToSight`）。系统SHALL遍历 `watcherSightOverrides.keySet()` 获取所有玩家 GUID，并从 `watcherSightOverrides` 获取对应阵营信息。

#### Scenario: Remove all users from sight on battle destroy
- **WHEN** `SightSystem.destroy()` 被调用
- **THEN** 系统循环所有玩家，调用 `removeUserFromSight(playerGuid, camp)` 清理视野观察者注册
- **AND** 系统完成所有清理后，继续后续销毁逻辑

#### Scenario: No users to remove on battle destroy
- **WHEN** `SightSystem.destroy()` 被调用且 `watcherSightOverrides` 为空
- **THEN** 系统不调用 `removeUserFromSight()`
- **AND** 系统继续后续销毁逻辑（无异常）
