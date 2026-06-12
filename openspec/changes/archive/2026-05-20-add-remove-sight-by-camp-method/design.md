## Context

当前Java `SightSystem` 已实现了 `getSightByCamp`（对应C++ `GetSightByCamp`），但缺少配对的移除方法 `removeSightByCamp`。这导致当玩家离开战场或战斗结束时，阵营视野没有被清理，可能造成内存泄漏。

本设计旨在对齐C++ `CSSBattle::RemoveSightByCamp(EGameObjectCamp eCamp)` 函数，添加Java对应的移除方法。

## Goals / Non-Goals

**Goals:**

- 实现 `removeSightByCamp(GameObjectCamp camp)` 方法，对齐C++ `CSSBattle::RemoveSightByCamp`
- 确保从 `CssSightMgr` 中删除视野对象
- 确保从 `campToSight` Map中移除引用
- 添加单元测试验证移除逻辑

**Non-Goals:**

- 不修改现有 `getSightByCamp` 方法
- 不在本变更中处理调用点（调用点的修改将在后续变更中处理）
- 不修改 `CssSightMgr.removeSight` 方法的实现

## Decisions

### 决策1: 方法签名

**选择**: `public void removeSightByCamp(GameObjectCamp camp)`

**理由**:
- 对齐C++函数签名 `void RemoveSightByCamp(EGameObjectCamp eCamp)`
- C++返回void，Java也返回void
- 参数类型从 `EGameObjectCamp` 映射到 `GameObjectCamp`

**替代方案**:
- 返回boolean表示是否成功移除：C++原函数是void，为了保持一致性，Java也应该是void

### 决策2: 空值处理

**选择**: 如果 `camp` 为 `null`，直接返回（不抛出异常）

**理由**:
- 对齐C++行为：C++中如果 `eCamp` 无效，`m_pSightMap.find(eCamp)` 会返回 `end()`，然后什么都不做
- Java中如果 `camp` 为 `null`，`campToSight.get(null)` 会返回 `null`，然后什么都不做
- 为了健壮性，显式检查 `null` 并提前返回

**替代方案**:
- 抛出 `NullPointerException`：过于严格，C++原函数不会抛出异常

### 决策3: 删除顺序

**选择**: 先从 `CssSightMgr` 中删除视野，再从 `campToSight` Map中移除

**理由**:
- 对齐C++代码顺序：`m_pSightMgr->RemoveSight(iter->second)` 在 `m_pSightMap.erase(iter)` 之前
- 确保视野对象被正确清理（从管理器中删除）
- 然后清理Map中的引用

**替代方案**:
- 先移除Map引用，再从管理器中删除：可能导致管理器中包含已被移除的视野引用

## Risks / Trade-offs

**[Risk] 调用点遗漏 → [Mitigation] 在后续变更中添加调用点，并确保单元测试覆盖**

**[Risk] 线程安全 → [Mitigation] 确保在战斗线程（BattleSession executor）中调用，不从外部线程直接调用**

**[Risk] 内存泄漏 → [Mitigation] 在 `SightSystem.destroy()` 中已经清理 `campToSight` Map，但添加 `removeSightByCamp` 可以更早清理不需要的阵营视野**
