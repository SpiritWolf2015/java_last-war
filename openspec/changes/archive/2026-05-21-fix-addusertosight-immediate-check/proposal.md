## Why

Java 的 `SightSystem.addUserToSight()` 方法在添加观察者后，仅设置 `lastSightFullUpdateMillis = 0` 来强制下一帧 tick 进行全量更新。这与 C++ `CSSightMgr::AddWatcherAndCheck()` 的行为不一致：C++ 在添加观察者后会**立即**检查所有视野对象，并发送 `Appear` 消息给新观察者。这导致 Java 中新进入战场的玩家/重连玩家/OB 观众需要等待一帧才能看到视野中的对象。

## What Changes

- 修改 `SightSystem.addUserToSight()` 方法，在添加观察者后立即执行视野检查（对齐 C++ `AddWatcherAndCheck` 的立即检查逻辑）
- 新增私有方法 `checkObjectsInSightForNewWatcher()` 封装立即检查逻辑
- **BREAKING**: 如果现有代码依赖 `addUserToSight` 的延迟检查行为（等待下一帧 tick），需要排查并修复

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `add-user-to-sight`: 修改 `addUserToSight` 方法的行为描述，从"延迟到下一帧 tick 检查"改为"添加观察者后立即检查视野对象并发送 Appear 消息"

## Impact

- **受影响代码**：
  - `scene-server/src/main/java/.../battle/system/SightSystem.java` 的 `addUserToSight()` 方法
  - 可能需要调整 `tick()` 方法中的全量更新逻辑（避免重复检查）
- **受影响 API**：`SightSystem.addUserToSight(long playerGuid, GameObjectCamp camp, boolean ifOBSight)` 的行为变更
- **性能影响**：立即检查会增加 `addUserToSight` 的同步开销，但消除了新观察者看不到对象的延迟问题
- **对齐 C++**：`CSSightMgr::AddWatcherAndCheck()` (SSightMgr.cpp:43-72)
