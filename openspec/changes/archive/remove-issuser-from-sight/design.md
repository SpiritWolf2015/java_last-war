## Context

C++ 的 `CSSBattle::RemoveISSUserToSight(EGameObjectCamp eCamp, CSSUser* pWatcher)` 函数负责从阵营视野中移除玩家观察者。这是 `AddISSUserToSight` 的逆操作，在以下场景调用：
- 玩家离开战场（`KickoutAllUser`）
- 玩家断线（`OnUserOffline`）
- 玩家英雄切换（`UserReconnectToBattleSS` 中先移除再添加）

目前 Java 视野系统缺少此功能，导致玩家离开战场时：
1. 玩家仍保留在 `CssSight.watchers` 中
2. `watcherSightOverrides` 中的玩家-视野绑定未被清理
3. 可能造成内存泄漏或视野状态异常

## Goals / Non-Goals

**Goals:**
- 实现 `SightSystem.removeUserFromSight(long playerGuid, GameObjectCamp camp)` 方法
- 对齐 C++ `RemoveISSUserToSight` 的函数签名和行为
- 从 `CssSight.watchers` 中移除玩家观察者
- 清理 `watcherSightOverrides` 中的玩家-视野绑定
- 确保线程安全（在 BattleSession executor 中执行）

**Non-Goals:**
- 不处理视野对象的清理（`CssSight` 生命周期由 `CssSightMgr` 管理）
- 不处理玩家重连逻辑（由调用方处理）
- 不修改 `CssSight.removeWatcher()` 的实现（复用现有方法）

## Decisions

### 1. 方法签名设计

**决策**：使用 `removeUserFromSight(long playerGuid, GameObjectCamp camp)`

**理由**：
- 对齐 C++ 函数签名 `RemoveISSUserToSight(EGameObjectCamp eCamp, CSSUser* pWatcher)`
- `playerGuid` 对应 C++ `CSSUser* pWatcher`（Java 使用玩家 GUID）
- `camp` 对应 C++ `EGameObjectCamp eCamp`（指定要从哪个阵营视野移除）

**替代方案**：
- 只考虑 `playerGuid`，自动查找玩家所在的阵营视野 →  rejected：C++ 原函数是按阵营查找的，需要保持行为一致

### 2. 获取视野方式

**决策**：使用 `getSightByCamp(camp, false, false)`（不自动创建）

**理由**：
- 对齐 C++ `GetSightByCamp(eCamp)` 调用（默认 `bIfAutoBuild=FALSE`）
- 如果阵营视野不存在，说明玩家已被清理，直接返回即可

### 3. 清理逻辑

**决策**：同时清理 `CssSight.watchers` 和 `watcherSightOverrides`

**理由**：
- `CssSight.watchers` 存储观察者列表，必须清理
- `watcherSightOverrides` 存储玩家-视野绑定，用于 `tick()` 时确定观察者使用的视野，必须清理
- 对齐 C++ 行为：C++ 中 `RemoveWatcher` 会从 `CSSight.watchers` 中移除玩家

### 4. 空值处理

**决策**：如果 `camp` 为 `null` 或 `playerGuid <= 0`，直接返回（无操作）

**理由**：
- 对齐 C++ 行为：如果 `GetSightByCamp` 返回 `NULL`，函数直接返回
- Java 额外检查 `camp == null` 和 `playerGuid <= 0`（防御性编程）

## Risks / Trade-offs

1. **[风险] 调用时机错误** → **缓解措施**：确保在玩家离开战场时调用，不在战斗中误调用
2. **[风险] 重复移除** → **缓解措施**：`CssSight.removeWatcher()` 内部应该处理重复移除的情况（需要验证）
3. **[风险] 线程安全** → **缓解措施**：确保只在 BattleSession executor 中调用此方法

## Open Questions

1. 是否需要发送 Disappear 消息给被移除的观察者？（C++ 中可能由调用方处理）
2. 是否需要在 `destroy()` 方法中批量清理所有玩家的视野绑定？
