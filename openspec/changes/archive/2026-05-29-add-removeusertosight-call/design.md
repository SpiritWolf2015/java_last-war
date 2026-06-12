## Context

C++ 的 `CSSBattle::RemoveISSUserToSight` 函数在 3 个场景被调用：

1. **战场清理时**（`KickoutAllUser`）：循环所有玩家，调用 `RemoveISSUserToSight(pcHero->GetCampID(), piUser)`
2. **玩家断线时**（`OnUserOffline`）：`if (pHero != NULL) RemoveISSUserToSight(pHero->GetCampID(), m_asBattleUserInfo[pos].piUser)`
3. **玩家重连时**（`UserReconnectToBattleSS`）：先调用 `RemoveISSUserToSight(pHero->GetCampID(), piUser)`，再调用 `AddISSUserToSight(piUser, pHero->GetCampID())`

Java 当前状态：
- `SightSystem.removeUserFromSight(long playerGuid, GameObjectCamp camp)` 已实现（对齐 C++ 函数逻辑）
- `SightSystem.onPlayerDisconnected(long playerGuid)` 已实现，但**未调用** `removeUserFromSight()`
- `BattleSession.sendReconnectWorldSnapshots(long playerGuid)` 已实现，但**未先调用** `removeUserFromSight()`
- 战场清理逻辑（对应 C++ `KickoutAllUser`）需要确认 Java 中的对应位置

## Goals / Non-Goals

**Goals:**

- 在 `SightSystem.onPlayerDisconnected()` 中调用 `removeUserFromSight()`，对齐 C++ `OnUserOffline`
- 在 `BattleSession.sendReconnectWorldSnapshots()` 中，重连前先调用 `removeUserFromSight()`，对齐 C++ `UserReconnectToBattleSS`
- 在战场清理逻辑中，循环所有玩家调用 `removeUserFromSight()`，对齐 C++ `KickoutAllUser`
- 确保调用 `removeUserFromSight()` 时能正确获取玩家阵营（`GameObjectCamp`）

**Non-Goals:**

- 不修改 `removeUserFromSight()` 的方法签名或实现逻辑（已在前一个变更中完成）
- 不修改 `onPlayerDisconnected()` 的现有行为（保留 `disconnectedWatchers` 和 `clearWatcherVisibility()` 调用）
- 不修改 `sendReconnectWorldSnapshots()` 的现有流程（仅在重连前添加 `removeUserFromSight()` 调用）

## Decisions

### 1. 调用点 1：玩家断线时（`onPlayerDisconnected`）

**决策**：在 `SightSystem.onPlayerDisconnected()` 中，调用 `removeUserFromSight(playerGuid, camp)`

**理由**：
- 对齐 C++ `OnUserOffline` 中的 `RemoveISSUserToSight` 调用
- 需要先从 `watcherSightOverrides` 或玩家英雄单位获取阵营信息
- 调用 `removeUserFromSight()` 后，仍保留 `disconnectedWatchers.add()` 和 `clearWatcherVisibility()` 调用（Java 特有逻辑）

**实现方式**：
```java
public void onPlayerDisconnected(long playerGuid) {
    if (playerGuid <= 0) {
        return;
    }
    
    // 获取玩家阵营（从 watcherSightOverrides 或单位注册表）
    GameObjectCamp camp = getCampByPlayerGuid(playerGuid);
    if (camp != null) {
        removeUserFromSight(playerGuid, camp);
    }
    
    disconnectedWatchers.add(playerGuid);
    clearWatcherVisibility(playerGuid, false);
}
```

### 2. 调用点 2：玩家重连时（`sendReconnectWorldSnapshots`）

**决策**：在 `BattleSession.sendReconnectWorldSnapshots()` 中，调用 `addUserToSightForReconnect()` **之前**，先调用 `removeUserFromSight()`

**理由**：
- 对齐 C++ `UserReconnectToBattleSS` 中的先移除再添加逻辑
- 防止重连时残留旧的视野注册状态
- 需要先获取玩家阵营信息

**实现方式**：
```java
public void sendReconnectWorldSnapshots(long playerGuid) {
    if (gateHelper.guardVoid(playerGuid <= 0, s -> s.sendReconnectWorldSnapshots(playerGuid))) {
        return;
    }
    
    // 对齐 C++：重连前先清理旧的视野注册
    Long heroObjGuid = getPlayerHeroObjGuid(playerGuid);
    if (heroObjGuid != null && heroObjGuid > 0) {
        GameUnit unit = getUnit(heroObjGuid);
        if (unit != null) {
            GameObjectCamp camp = unit.getCamp();
            if (camp != null) {
                sightSystem.removeUserFromSight(playerGuid, camp);
            }
        }
    }
    
    // 对齐 C++ CSSBattle::UserReconnectToBattleSS：调用 AddISSUserToSight
    addUserToSightForReconnect(playerGuid);
    
    // ... 后续逻辑
}
```

### 3. 调用点 3：战场清理时（对应 C++ `KickoutAllUser`）

**决策**：在 `SightSystem.destroy()` 或战场清理逻辑中，循环所有玩家调用 `removeUserFromSight()`

**理由**：
- 对齐 C++ `KickoutAllUser` 中的循环清理逻辑
- 确保战场销毁时，所有玩家的视野注册都被清理
- 需要遍历 `watcherSightOverrides` 或玩家注册表

**实现方式**：
```java
public void destroy() {
    // 清理所有玩家的视野注册
    for (Long playerGuid : new HashSet<>(watcherSightOverrides.keySet())) {
        GameObjectCamp camp = watcherSightOverrides.get(playerGuid);
        if (camp != null) {
            removeUserFromSight(playerGuid, camp);
        }
    }
    
    // ... 后续清理逻辑
}
```

**替代方案**：
- 在 `BattleSession.destroy()` 中调用 `SightSystem.destroy()` → accepted：战场销毁时统一清理

## Risks

- **风险 1**：`onPlayerDisconnected()` 中调用 `removeUserFromSight()` 可能影响重连恢复逻辑
  - **缓解措施**：保留 `disconnectedWatchers` 和 `clearWatcherVisibility()` 调用，仅添加 `removeUserFromSight()` 调用
  
- **风险 2**：重连前调用 `removeUserFromSight()` 可能导致短暂视野丢失
  - **缓解措施**：后续立即调用 `addUserToSightForReconnect()` 重新添加，符合 C++ 原逻辑

- **风险 3**：获取玩家阵营信息可能失败（玩家已离线，英雄单位已被销毁）
  - **缓解措施**：添加空值检查，获取失败时仅记录日志，不阻断流程
