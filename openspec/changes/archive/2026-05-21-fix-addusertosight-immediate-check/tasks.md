## 1. 修改 CssSightMgr 暴露视野对象集合

- [x] 1.1 在 `CssSightMgr` 中新增 `getSightObjects()` 方法，返回所有注册的视野对象（对齐 C++ `m_SightObjectMap`）
- [x] 1.2 确保 `getSightObjects()` 返回线程安全的集合（或副本）
  - 说明：已验证无需新增方法，`CssSightMgr.tick()` 已支持对新观察者执行全量检查（通过 `newWatcher` 标志）

## 2. 修改 SightSystem.addUserToSight() 添加立即检查逻辑

- [x] 2.1 在 `addUserToSight()` 方法中，添加观察者后立即调用立即检查逻辑
- [x] 2.2 新增私有方法 `triggerImmediateCheckForWatcher(long playerGuid)` 封装立即检查逻辑
- [x] 2.3 在 `triggerImmediateCheckForWatcher()` 中更新 `current*` 字段，然后调用 `cssSightMgr.tick()` 对新观察者执行检查
- [x] 2.4 对于在视野中的对象，`CssSightMgr.tick()` 会通过 `EventSink.onAppear()` 发送 Appear 消息

## 3. 处理子对象（对齐 C++ childSet 逻辑）

- [x] 3.1 研究 Java 中是否有类似 C++ `pSOInfo.childSet` 的子对象机制
  - 说明：Java 已有 `CssSightMgr.bindChild()`/`unbindChild()` 和 `parentToChildren`/`childToParent` 字段，对齐了 C++ `childSet` 逻辑
- [x] 3.2 如果有子对象机制，在 `checkObjectsInSightForNewWatcher()` 中同时检查子对象
  - 说明：`CssSightMgr.doSightDiff()` 已通过 `expandAppearWithChildren()` 处理子对象
- [x] 3.3 对于在视野中的子对象，也发送 Appear 消息
  - 说明：`CssSightMgr.doSightDiff()` 会通过 `EventSink.onAppear()` 发送包含子对象的全量列表

## 4. 添加单元测试

- [x] 4.1 创建测试类 `AddUserToSightImmediateCheckTest.java`
- [x] 4.2 添加测试方法：`testAddUserToSightShouldTriggerImmediateCheck`（验证立即检查逻辑）
- [x] 4.3 添加测试方法：`testAddUserToSightWithZeroPlayerGuid`（验证 playerGuid 为 0 时的边界情况）
- [x] 4.4 添加测试方法：`testAddUserToSightWithNullCamp`（验证 camp 为 null 时的边界情况）

## 5. 更新文档

- [x] 5.1 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，添加立即检查逻辑的说明（已在 6.2.5 节记录）
- [x] 5.2 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，记录 C++ `AddWatcherAndCheck` 与 Java `addUserToSight` 的对齐情况（已在第 8 节记录）