## 1. 修改 SightSystem 添加 removeUserFromSight 方法

- [x] 1.1 在 `SightSystem` 中添加 `removeUserFromSight(long playerGuid, GameObjectCamp camp)` 方法签名（对齐 C++ `RemoveISSUserToSight`）
- [x] 1.2 实现方法：当 `camp` 为 `null` 或 `playerGuid <= 0` 时直接返回（无操作）
- [x] 1.3 实现方法：通过 `getSightByCamp(camp, false, false)` 获取阵营视野（不自动创建）
- [x] 1.4 实现方法：如果视野存在，调用 `sight.removeWatcher(playerGuid)` 移除观察者
- [x] 1.5 实现方法：清理 `watcherSightOverrides.remove(playerGuid)` 中的玩家-视野绑定

## 2. 添加单元测试

- [x] 2.1 创建测试类 `RemoveUserFromSightTest.java`
- [x] 2.2 添加测试方法：`testRemoveUserFromSightWhenSightExists`（验证视野存在时移除观察者）
- [x] 2.3 添加测试方法：`testRemoveUserFromSightWhenSightNotExists`（验证视野不存在时什么都不做）
- [x] 2.4 添加测试方法：`testRemoveUserFromSightWithNullCamp`（验证 camp 为 null 时什么都不做）
- [x] 2.5 添加测试方法：`testRemoveUserFromSightWithInvalidPlayerGuid`（验证 playerGuid <= 0 时什么都不做）

## 3. 更新文档

- [x] 3.1 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，添加 `removeUserFromSight` 方法分析和 Java 实现（已在第 10 节记录）
- [x] 3.2 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，记录 C++ `RemoveISSUserToSight` 与 Java `removeUserFromSight` 的对齐情况（已在第 11 节记录）
