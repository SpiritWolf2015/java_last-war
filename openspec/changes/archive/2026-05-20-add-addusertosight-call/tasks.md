## 1. 添加玩家进入战场时的调用点

- [x] 1.1 在 `BattleSession.startBattle()` 方法中，调用 `addAllPlayersToSight()`（对齐 C++ 调用点 1）
- [x] 1.2 实现 `addAllPlayersToSight()` 方法：循环所有玩家，调用 `addUserToSight(playerGuid, camp, false)`
- [x] 1.3 添加空值检查：如果 `camp == null` 或 `playerGuid <= 0`，不调用 `addUserToSight`
- [x] 1.4 添加方法注释，说明对齐 C++ `CSSBattle::SetBattleState` 中的调用点

## 2. 添加玩家重连时的调用点

- [x] 2.1 在 `BattleSession.sendReconnectWorldSnapshots()` 方法中，调用 `addUserToSightForReconnect(playerGuid)`（对齐 C++ 调用点 2）
- [x] 2.2 实现 `addUserToSightForReconnect()` 方法：获取玩家阵营并调用 `addUserToSight(playerGuid, camp, false)`
- [x] 2.3 添加空值检查：如果 `camp == null` 或 `playerGuid <= 0`，不调用 `addUserToSight`
- [x] 2.4 添加方法注释，说明对齐 C++ `CSSBattle::UserReconnectToBattleSS` 中的调用点

## 3. 添加 OB 观众进入战场时的调用点

- [x] 3.1 在 `NotifyOBUserHandler.handle()` 方法中，调用 `addUserToSight(playerGuid, GameObjectCamp.ALL_PEACE, true)`（对齐 C++ 调用点 3）
- [x] 3.2 在设置玩家为 OB 观众之后，添加 `addUserToSight` 调用
- [x] 3.3 添加 OB 观众判断逻辑：通过 `session.isPlayerObserver(playerGuid)` 判断是否为 OB 观众
- [x] 3.4 添加方法注释，说明对齐 C++ `CSSBattle::SyncOBSystems` 中的调用点

## 4. 添加单元测试

- [x] 4.1 创建测试类 `AddUserToSightCallTest.java`
- [x] 4.2 添加测试方法：`testAddUserToSightCalledWhenPlayerEntersBattle`
- [x] 4.3 添加测试方法：`testAddUserToSightCalledWhenPlayerReconnects`
- [x] 4.4 添加测试方法：`testAddUserToSightCalledWhenOBServerEntersBattle`
- [x] 4.5 添加测试方法：`testAddUserToSightNotCalledWhenCampIsNull`

## 5. 更新文档

- [x] 5.1 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，添加调用点分析章节（第 9 节）
- [x] 5.2 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，记录 Java 调用点与 C++ 调用点的对应关系
