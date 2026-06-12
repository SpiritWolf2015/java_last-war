## Why

Java 场景服务器中没有严格按 C++ 的方法签名实现 `GetSightByCamp` 函数，导致没有对应 C++ 的 `GetSightByCamp` 函数的调用流程逻辑链条的逻辑。为了完全对齐 C++ 实现，需要在 Java 中按相同签名实现该方法。

## What Changes

- 在 `SightSystem.java` 中新增 `getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)` 方法
- 该方法严格对齐 C++ `CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild, bool bIfOBSight)` 的方法签名和功能
- 修改 `SightSystem.java` 中与阵营视野相关的调用点，使用新的 `getSightByCamp` 方法替代现有的 `getSightForWatcher` 方法中的相关逻辑

## Capabilities

### New Capabilities

- `get-sight-by-camp-method`: 实现 `getSightByCamp` 方法，对齐 C++ `GetSightByCamp` 函数的方法签名和功能

### Modified Capabilities

- `sight-system`: 修改 `SightSystem` 类，添加 `getSightByCamp` 方法，并调整相关调用点

## Impact

- **受影响的代码**: `SightSystem.java`
- **受影响的 API**: 新增 `getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)` 方法
- **受影响的系统**: 视野系统（Sight System）
- **受影响的调用点**: 
  - `AddISSUserToSight` 对应 Java 中的添加用户到视野的逻辑
  - `RemoveISSUserToSight` 对应 Java 中的从视野移除用户的逻辑
  - `AddSightLight` 对应 Java 中的添加视野光源的逻辑
  - `RemoveSightLight` 对应 Java 中的移除视野光源的逻辑
