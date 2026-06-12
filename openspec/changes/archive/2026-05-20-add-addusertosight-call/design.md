## Context

当前 Java `SightSystem` 已实现 `addUserToSight(long playerGuid, GameObjectCamp camp, boolean ifOBSight)` 方法（对齐 C++ `CSSBattle::AddISSUserToSight`）。但缺少在正确时机调用该方法的逻辑。

C++ 中有 3 个调用点：
1. **战场开始时**（SSBattle.cpp:433）：循环所有玩家，调用 `AddISSUserToSight(pIUser, pIUser->GetCampID())`
2. **玩家重连时**（SSBattle.cpp:902）：调用 `AddISSUserToSight(piUser, pHero->GetCampID())`
3. **OB 观众进入时**（SSBattle_Func.cpp:213）：调用 `AddISSUserToSight(piUser, eGOCamp_AllPeace, TRUE)`

本设计旨在添加这些调用点，确保 Java 代码与 C++ 行为完全对齐。

## Goals / Non-Goals

**Goals:**

- 在玩家进入战场时调用 `addUserToSight(playerGuid, camp, false)`（对齐 C++ 调用点 1）
- 在玩家重连时调用 `addUserToSight(playerGuid, camp, false)`（对齐 C++ 调用点 2）
- 在 OB 观众进入时调用 `addUserToSight(playerGuid, GameObjectCamp.ALL_PEACE, true)`（对齐 C++ 调用点 3）
- 添加单元测试验证调用点逻辑

**Non-Goals:**

- 不修改 `addUserToSight` 方法本身的实现
- 不修改 `SightSystem.tick()` 的自动视野分配逻辑
- 不处理移除逻辑（移除逻辑已在 `removeSightByCamp` 中实现）

## Decisions

### 决策1: 玩家进入战场时的调用点

**选择**: 在 `BattleEntryAppService.enterBattle()` 方法中，玩家成功加入战场后调用 `addUserToSight`

**理由**:
- C++ 中在 `CSSBattle::SetBattleState` 中循环所有玩家并调用 `AddISSUserToSight`
- Java 中 `BattleEntryAppService.enterBattle()` 是玩家进入战场的主要入口
- 需要在玩家加入战场后立即调用 `addUserToSight`，而不是等待下一次 `tick()`

**替代方案**:
- 在 `SightSystem.tick()` 中自动处理：但 C++ 是立即调用，不是等待 tick

### 决策2: 玩家重连时的调用点

**选择**: 在 `BattleReconnectAssembler` 或相关的重连处理方法中调用 `addUserToSight`

**理由**:
- C++ 中在 `CSSBattle::UserReconnectToBattleSS` 中调用 `AddISSUserToSight`
- Java 中需要找到对应的重连处理逻辑
- 需要在玩家重连成功后立即调用 `addUserToSight`

**替代方案**:
- 在 `SightSystem.rebuildWatcherVisibilityForReconnect()` 中调用：但该方法已经处理了重连逻辑，可能需要在此方法中添加调用

### 决策3: OB 观众进入时的调用点

**选择**: 在 OB 观众进入战场的相关逻辑中调用 `addUserToSight(playerGuid, GameObjectCamp.ALL_PEACE, true)`

**理由**:
- C++ 中在 `CSSBattle::SyncOBSystems` 中调用 `AddISSUserToSight(piUser, eGOCamp_AllPeace, TRUE)`
- Java 中需要找到对应的 OB 观众处理逻辑
- 需要传递 `ifOBSight=true` 以设置视野类型为 `SightType.OB`

**替代方案**:
- 在 `SightSystem` 中统一处理 OB 观众：但 C++ 是在 `SyncOBSystems` 中显式调用的

### 决策4: 获取玩家阵营的方式

**选择**: 通过 `GameUnit` 或 `BattlePlayer` 获取玩家阵营

**理由**:
- C++ 中通过 `pIUser->GetCampID()` 或 `pHero->GetCampID()` 获取阵营
- Java 中需要找到对应的方法获取玩家阵营
- 可能通过 `GameUnit.getCamp()` 或类似的 API

**替代方案**:
- 从 `BattleSession` 或 `PlayerRegistry` 中获取阵营信息

## Risks / Trade-offs

**[Risk] 调用点遗漏 → [Mitigation] 确保单元测试覆盖所有调用点**

**[Risk] 线程安全 → [Mitigation] 确保在战斗线程（BattleSession executor）中调用 `addUserToSight`**

**[Risk] 重复调用 → [Mitigation] 在 `addUserToSight` 方法中添加幂等性检查（如果玩家已经在视野中，不要重复添加）**

## Open Questions

1. **Java 中玩家进入战场的具体入口是哪个方法？**
   - 可能是 `BattleEntryAppService.enterBattle()`
   - 需要进一步确认

2. **Java 中玩家重连的具体入口是哪个方法？**
   - 可能是 `BattleReconnectAssembler` 中的某个方法
   - 需要进一步确认

3. **Java 中 OB 观众进入的具体入口是哪个方法？**
   - 可能是 `SightSystem` 中的某个方法
   - 需要进一步确认

4. **如何获取玩家的阵营信息？**
   - 可能需要通过 `GameUnit` 或 `BattlePlayer` 获取
   - 需要进一步研究
