# Design: 修复 SightSystem 相关的 7 个失败测试

## 问题根因分析

### 1. `aoiSendToVisibleWatchers()` 未正确检查 owner-only 可见性

**影响测试**：
- `testPrivateEffectOwnerOnlyVisibility`
- `testTrapOwnerOnlyVisibility`
- `unregisterUnitShouldCleanupOwnedSightObjectsAndExtraLights`

**根因**：`aoiSendToVisibleWatchers()` (SightSystem.java:1263) 使用 `cssSightMgr.getWatchersForObject(objGuid)` 获取可见 watcher 集合，但该方法返回的是**所有能看到该对象的 watcher**（基于距离判断），而不是基于** owner-only 语义**过滤后的集合。

**当前逻辑**（SightSystem.java:1275-1296）：
```java
Set<Long> watchers = cssSightMgr.getWatchersForObject(objGuid);
// 同阵营视野共享：将同阵营的所有 watcher 都加入 dst
// 问题：对于 owner-only 对象，这里会把同阵营其他玩家也加入
```

**解决方案**：在 `aoiSendToVisibleWatchers()` 中增加 owner-only 检查：
```java
// 检查 owner-only 可见性
ISSightObject sightObject = sightRegistryCenter.getObject(objGuid);
if (sightObject != null && sightObject.isOwnerOnly()) {
    Long ownerPlayerGuid = session.resolvePlayerGuidByHeroObjGuid(sightObject.getOwnerObjGuid());
    if (ownerPlayerGuid != null && ownerPlayerGuid > 0) {
        dst.clear();
        dst.add(ownerPlayerGuid);
    }
}
```

---

### 2. `aoiSendToVisibleWatchers()` 未正确检查 special-group 可见性

**影响测试**：
- `specialSightKeyShouldControlScopedLevelObjectVisibility`
- `specialRangeShouldRouteBroadcastsBySpecialSightKey`

**根因**：`aoiSendToVisibleWatchers()` 没有检查 SPECIAL 分组可见性。对于 `specialGroup > 0` 的对象，应该只发送给绑定到该 specialGroup 的 watcher。

**解决方案**：在 `aoiSendToVisibleWatchers()` 中增加 special-group 检查：
```java
// 检查 special-group 可见性
if (sightObject != null && sightObject.getSpecialGroup() > 0) {
    Set<Long> eligibleWatchers = getWatchersBySpecialGroup(sightObject.getSpecialGroup());
    dst.retainAll(eligibleWatchers); // 只保留绑定到该分组的 watcher
}
```

---

### 3. `seedRangeToCurrentWatchers()` 可能违反 `MAX_SIGHTS_PER_OBJECT` 限制

**影响测试**：`rangeSeedShouldRespectMaxSightContainers`

**根因**：`seedRangeToCurrentWatchers()` (SightSystem.java:1790) 使用 `getWatchersForPosition()` 获取所有位置的 watcher，然后逐个 seed。但是 `CssSightMgr.MAX_SIGHTS_PER_OBJECT` 限制的是**一个对象最多能加入几个 sight 容器**，而不是**一个 sight 容器最多能包含几个对象**。

**当前逻辑**：
```java
Set<Long> watchers = (sightObject.getSpecialGroup() > 0)
        ? getWatchersBySpecialGroup(sightObject.getSpecialGroup())
        : getWatchersForPosition(sightObject.getPos());
// 问题：getWatchersForPosition() 返回的是所有位置的 watcher，可能包括多个阵营的 watcher
// 导致 Range 被加入到超过 MAX_SIGHTS_PER_OBJECT 个 sight 容器
```

**解决方案**：修改 `seedRangeToCurrentWatchers()`，确保 Range 只加入到**符合条件的 sight 容器**，不超过 `MAX_SIGHTS_PER_OBJECT` 限制。

---

### 4. `rangeLightShouldRevealEnemyAndBeRemovedOnEnd` 失败

**根因**：可能是 `notifySkillModelRange()` 没有正确将 Range 注册为 Light 到对应阵营的 `CssSight`。

**解决方案**：检查 `registerOrUpdateRangeModelInternal()` 方法，确保 Range 被正确注册为 Light。

---

## 修改方案

### 修改 1：`aoiSendToVisibleWatchers()` 增加 owner-only 和 special-group 检查

**文件**：`SightSystem.java`

**位置**：第 1275-1317 行

**修改内容**：
1. 在获取 `watchers` 集合后，检查对象的 `isOwnerOnly()` 属性
2. 如果是 owner-only 对象，只保留 owner 在 `dst` 集合中
3. 检查对象的 `getSpecialGroup()` 属性
4. 如果是 special-group 对象，只保留绑定到该分组的 watcher 在 `dst` 集合中

---

### 修改 2：`seedRangeToCurrentWatchers()` 遵守 `MAX_SIGHTS_PER_OBJECT` 限制

**文件**：`SightSystem.java`

**位置**：第 1790-1816 行

**修改内容**：
1. 修改 `getWatchersForPosition()` 的逻辑，确保 Range 只加入到符合条件的 sight 容器
2. 或者，在 `seedRangeToCurrentWatchers()` 中显式检查已加入的 sight 容器数量，不超过 `MAX_SIGHTS_PER_OBJECT`

---

### 修改 3：确保 `registerOrUpdateRangeModelInternal()` 正确注册 Range 为 Light

**文件**：`SightSystem.java`

**位置**：第 1531-1628 行

**修改内容**：
1. 检查 `campSights.computeIfAbsent()` 的逻辑，确保 CssSight 被正确创建和缓存
2. 检查 `campSight.addSightLight(sightObject)` 的调用，确保 Light 被正确注册

---

## 验证方案

1. **运行失败的测试**：确保 7 个失败的测试都通过
2. **运行所有测试**：确保没有引入新的失败
3. **代码审查**：确保修改对齐 C++ 设计
