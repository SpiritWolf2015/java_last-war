## Why

C++ 的 `CSSBattle::RemoveISSUserToSight` 函数在 3 个关键场景被调用：
1. **战场清理时**（`KickoutAllUser`）：循环所有玩家，移除其视野观察者注册
2. **玩家断线时**（`OnUserOffline`）：立即移除玩家的视野观察者注册
3. **玩家重连时**（`UserReconnectToBattleSS`）：先移除旧的视野注册，再重新添加（防止脏状态）

Java 的 `SightSystem.removeUserFromSight()` 方法已经实现（对齐 C++ 函数逻辑），但**没有任何地方调用它**。这导致：
- 玩家离开战场时，视野观察者注册未被清理，可能造成内存泄漏
- 玩家断线时，观察者仍保留在视野中，直到 GC 或手动清理
- 玩家重连时，未先清理旧的视野注册，可能残留脏状态

需要移植 C++ 的调用链到 Java，确保视野系统在正确的时机清理观察者注册。

## What Changes

- **修改 `SightSystem.onPlayerDisconnected()`**：在玩家断线时，调用 `removeUserFromSight()` 清理视野观察者注册（对齐 C++ `OnUserOffline`）
- **修改 `BattleSession.sendReconnectWorldSnapshots()`**：在玩家重连时，先调用 `removeUserFromSight()` 清理旧状态，再调用 `addUserToSightForReconnect()`（对齐 C++ `UserReconnectToBattleSS`）
- **修改战场清理逻辑**：在战场销毁时，循环所有玩家调用 `removeUserFromSight()`（对齐 C++ `KickoutAllUser`）
- **BREAKING**：无（仅添加调用点，不影响现有 API）

## Capabilities

### Modified Capabilities

- `remove-user-from-sight`：新增 3 个调用点，完善视野清理链路

## Impact

- **受影响的代码**：
  - `SightSystem.java`：`onPlayerDisconnected()` 方法需要调用 `removeUserFromSight()`
  - `BattleSession.java`：`sendReconnectWorldSnapshots()` 方法需要在重连前调用 `removeUserFromSight()`
  - `BattleSession.java` 或 `SightSystem.java`：战场销毁逻辑需要循环调用 `removeUserFromSight()`
- **受影响的 API**：无（仅内部调用）
- **对齐 C++**：
  - 调用点 1：`CSSBattle::KickoutAllUser()` (SSBattle.cpp:131-143)
  - 调用点 2：`CSSBattle::OnUserOffline()` (SSBattle.cpp:690)
  - 调用点 3：`CSSBattle::UserReconnectToBattleSS()` (SSBattle.cpp:896)
