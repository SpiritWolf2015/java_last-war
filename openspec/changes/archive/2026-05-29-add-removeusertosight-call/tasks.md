## 1. 添加玩家断线时的调用点

- [x] 1.1 在 `SightSystem.onPlayerDisconnected(long playerGuid)` 方法中，调用 `removeUserFromSight(playerGuid, camp)`（对齐 C++ `OnUserOffline`）
- [x] 1.2 实现获取玩家阵营逻辑：先从 `watcherSightOverrides` 获取，若获取失败则从玩家英雄单位获取
- [x] 1.3 添加空值检查：如果 `camp == null`，仅记录日志，不阻断流程
- [x] 1.4 确保调用 `removeUserFromSight()` 后，仍保留 `disconnectedWatchers.add()` 和 `clearWatcherVisibility()` 调用

## 2. 添加玩家重连时的调用点

- [x] 2.1 在 `BattleSession.sendReconnectWorldSnapshots(long playerGuid)` 方法中，调用 `addUserToSightForReconnect(playerGuid)` **之前**，先调用 `removeUserFromSight(playerGuid, camp)`（对齐 C++ `UserReconnectToBattleSS`）
- [x] 2.2 实现获取玩家阵营逻辑：通过 `getPlayerHeroObjGuid(playerGuid)` 获取英雄 GUID，再通过 `getUnit(heroObjGuid)` 获取单位，最后获取阵营
- [x] 2.3 添加空值检查：如果 `camp == null`，仅记录日志，不阻断流程
- [x] 2.4 添加方法注释，说明对齐 C++ `UserReconnectToBattleSS` 中的先移除再添加逻辑

## 3. 添加战场销毁时的调用点

- [x] 3.1 在 `SightSystem.destroy()` 方法中，循环所有玩家调用 `removeUserFromSight(playerGuid, camp)`（对齐 C++ `KickoutAllUser`）
- [x] 3.2 实现循环逻辑：遍历 `watcherSightOverrides.keySet()` 获取所有玩家 GUID，并从 `watcherSightOverrides` 获取对应阵营信息
- [x] 3.3 添加空值检查：如果 `camp == null`，跳过该玩家，继续处理下一个
- [x] 3.4 确保循环完成后，继续后续销毁逻辑（清理 `camps`、`watcherSightOverrides`、`disconnectedWatchers` 等）

## 4. 添加单元测试

- [x] 4.1 创建测试类 `RemoveUserFromSightCallTest.java`
- [x] 4.2 添加测试方法：`testRemoveUserFromSightCalledWhenPlayerDisconnects`（验证玩家断线时调用 `removeUserFromSight`）
- [x] 4.3 添加测试方法：`testRemoveUserFromSightCalledBeforeReconnect`（验证玩家重连前调用 `removeUserFromSight`）
- [x] 4.4 添加测试方法：`testRemoveUserFromSightCalledWhenBattleDestroy`（验证战场销毁时循环调用 `removeUserFromSight`）
- [x] 4.5 添加测试方法：`testRemoveUserFromSightNotCalledWhenCampNull`（验证阵营为 null 时不调用 `removeUserFromSight`）

## 5. 更新文档

- [x] 5.1 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，添加 `removeUserFromSight` 调用链分析（第 11 节）
- [x] 5.2 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，记录 C++ 调用点与 Java 调用点的对应关系（更新第 9.3 节表格）
