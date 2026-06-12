## Why

C++ 的 `CSSBattle::RemoveISSUserToSight` 函数负责从阵营视野中移除玩家观察者，这是 `AddISSUserToSight` 的逆操作。目前 Java 视野系统缺少这个功能，导致玩家离开战场时，其观察者注册信息未被正确清理，可能造成内存泄漏或视野状态异常。需要移植该功能到 Java，确保玩家离开战场时视野系统状态正确清理。

## What Changes

- 在 `SightSystem` 中新增 `removeUserFromSight(long playerGuid, GameObjectCamp camp)` 方法，对齐 C++ `CSSBattle::RemoveISSUserToSight(EGameObjectCamp eCamp, CSSUser* pWatcher)`
- 该方法将玩家从指定阵营视野的观察者列表中移除
- 同时清理 `watcherSightOverrides` 中的玩家-视野绑定关系
- **BREAKING**: 无（新增方法，不影响现有 API）

## Capabilities

### New Capabilities

- `remove-user-from-sight`: 新增从阵营视野移除玩家观察者的能力，对齐 C++ `RemoveISSUserToSight` 函数逻辑

### Modified Capabilities

（无）

## Impact

- **受影响的代码**：
  - `scene-server/src/main/java/.../battle/system/SightSystem.java` 需要新增 `removeUserFromSight()` 方法
  - 可能需要调整 `destroy()` 方法中的清理逻辑
- **受影响的 API**：新增 `SightSystem.removeUserFromSight(long playerGuid, GameObjectCamp camp)` 方法
- **对齐 C++**：`CSSBattle::RemoveISSUserToSight(EGameObjectCamp eCamp, CSSUser* pWatcher)` (SSBattle.cpp:983-991)
- **调用点**：需要在玩家离开战场时调用此方法（后续变更处理）
