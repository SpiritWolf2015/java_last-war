# Proposal: 修复 SightSystem 相关的 7 个失败测试

## 概述

当前 `SightSystem` 有 7 个测试失败，这些失败与之前的重构（移除 `SightKey`、修改 `getOrCreateSightForWatcher()` 使用共享 `CssSight` 实例）有关。

本 proposal 建议修复这些测试，确保 `SightSystem` 的可见性控制（camp sight、special sight、owner-only 对象）正常工作。

---

## 背景与动机

### 失败的测试

1. **`rangeSeedShouldRespectMaxSightContainers`** (`SightRangeLightLifecycleTest`)
   - 期望：普通 Range 的即时 seed 最多只能进入 3 个不同 sight 容器
   - 实际：加入了 4 个
   - 原因：`notifySkillModelRange()` 创建的 Range 被加入了超过 `CssSightMgr.MAX_SIGHTS_PER_OBJECT` 个 sight

2. **`rangeLightShouldRevealEnemyAndBeRemovedOnEnd`** (`SightRangeLightLifecycleTest`)
   - 期望：Range Light 对同阵营 watcher 应可见
   - 实际：不可见
   - 原因：`notifySkillModelRange()` 没有正确将 Range 注册为 Light 到对应阵营的 `CssSight`

3. **`specialSightKeyShouldControlScopedLevelObjectVisibility`** (`SightSpecialKeyScopedVisibilityTest`)
   - 期望：未绑定 SPECIAL 分组的 watcher 不可见
   - 实际：可见
   - 原因：`registerOrUpdateSpecialLevelObjectModel()` 没有正确绑定到 special sight

4. **`specialRangeShouldRouteBroadcastsBySpecialSightKey`** (`SightSpecialRangeRoutingTest`)
   - 期望：未绑定 SPECIAL 分组的 watcher 不应收到 Leading 广播
   - 实际：收到了
   - 原因：`notifySkillModelRangeInSpecialSight()` 没有正确路由到 special sight

5. **`testPrivateEffectOwnerOnlyVisibility`** (`SightVirtualObjectNewWatcherTest`)
   - 期望：其他玩家不应看到 private effect
   - 实际：看到了
   - 原因：`registerOrUpdatePrivateEffectModel()` 没有正确设置 owner-only 可见性

6. **`testTrapOwnerOnlyVisibility`** (`SightVirtualObjectNewWatcherTest`)
   - 期望：同阵营其他玩家不应看到 trap
   - 实际：看到了
   - 原因：`registerOrUpdateTrapModel()` 没有正确设置 owner-only 可见性

7. **`unregisterUnitShouldCleanupOwnedSightObjectsAndExtraLights`** (`BattleWorldLifecycleServiceTest`)
   - 期望：owner 删除后，owner-only 虚拟对象不应残留在旧可见索引中
   - 实际：还在
   - 原因：`unregisterUnit()` 没有正确清理 owner-only 对象和 extra light

### 根本原因分析

这些测试失败都与 `SightSystem` 的以下方法有关：

1. **`notifySkillModelRange()`** - 创建 Range 作为 Light，需要正确注册到对应阵营的 `CssSight`
2. **`notifySkillModelRangeInSpecialSight()`** - 创建 Range 到 special sight，需要正确路由
3. **`registerOrUpdateSpecialLevelObjectModel()`** - 创建 special level object，需要正确绑定到 special sight
4. **`registerOrUpdatePrivateEffectModel()`** - 创建 private effect，需要正确设置 owner-only 可见性
5. **`registerOrUpdateTrapModel()`** - 创建 trap，需要正确设置 owner-only 可见性
6. **`unregisterUnit()`** - 清理 unit 时，需要正确清理其拥有的 sight 对象和 extra light

---

## 解决方案

### 1. 修复 `notifySkillModelRange()` 的 Range Light 注册逻辑

**问题**：`notifySkillModelRange()` 创建的 Range 没有被正确注册为 Light 到对应阵营的 `CssSight`。

**解决方案**：
- 修改 `notifySkillModelRange()`，使其正确获取 caster 的阵营，并将 Range 注册到该阵营的 `CssSight`
- 确保 `notifySkillModelRange()` 遵守 `CssSightMgr.MAX_SIGHTS_PER_OBJECT` 限制

### 2. 修复 `notifySkillModelRangeInSpecialSight()` 的路由逻辑

**问题**：`notifySkillModelRangeInSpecialSight()` 没有正确路由到 special sight。

**解决方案**：
- 修改 `notifySkillModelRangeInSpecialSight()`，使其正确获取 specialGroup 对应的 `CssSight`
- 将 Range 注册到 special sight，而不是默认的 camp sight

### 3. 修复 `registerOrUpdateSpecialLevelObjectModel()` 的 special sight 绑定逻辑

**问题**：`registerOrUpdateSpecialLevelObjectModel()` 没有正确绑定到 special sight。

**解决方案**：
- 修改 `registerOrUpdateSpecialLevelObjectModel()`，使其正确获取 specialGroup 对应的 `CssSight`
- 将 Level Object 注册到 special sight，而不是默认的 camp sight

### 4. 修复 `registerOrUpdatePrivateEffectModel()` 的 owner-only 可见性逻辑

**问题**：`registerOrUpdatePrivateEffectModel()` 没有正确设置 owner-only 可见性。

**解决方案**：
- 修改 `registerOrUpdatePrivateEffectModel()`，使其正确设置 `VirtualSightObject` 的 `ownerObjGuid`
- 确保 `aoiSendToVisibleWatchers()` 正确检查 owner-only 可见性

### 5. 修复 `registerOrUpdateTrapModel()` 的 owner-only 可见性逻辑

**问题**：`registerOrUpdateTrapModel()` 没有正确设置 owner-only 可见性。

**解决方案**：
- 修改 `registerOrUpdateTrapModel()`，使其正确设置 `VirtualSightObject` 的 `ownerObjGuid`
- 确保 `aoiSendToVisibleWatchers()` 正确检查 owner-only 可见性

### 6. 修复 `unregisterUnit()` 的清理逻辑

**问题**：`unregisterUnit()` 没有正确清理 owner-only 对象和 extra light。

**解决方案**：
- 修改 `unregisterUnit()`，使其正确清理 unit 拥有的所有 sight 对象（private effect、trap 等）
- 确保 `unregisterUnit()` 正确回收 unit 作为 Light 注册的 Range

---

## 影响范围

### 需要修改的文件

1. **`SightSystem.java`**：
   - 修改 `notifySkillModelRange()` 方法
   - 修改 `notifySkillModelRangeInSpecialSight()` 方法
   - 修改 `registerOrUpdateSpecialLevelObjectModel()` 方法
   - 修改 `registerOrUpdatePrivateEffectModel()` 方法
   - 修改 `registerOrUpdateTrapModel()` 方法
   - 修改 `unregisterUnit()` 方法（或在 `BattleSession` 中）

2. **测试文件**（可能需要更新测试用例以对齐新的实现）

---

## 收益

1. **修复所有失败的测试**：确保 `SightSystem` 的可见性控制正常工作
2. **对齐 C++ 设计**：确保 Java 实现与 C++ `CSSightMgr` 和 `CSSBattle` 的设计一致
3. **提高代码质量**：修复潜在的 bug，提高代码的健壮性和可维护性

---

## 风险与缓解

| 风险 | 缓解措施 |
|------|-----------|
| 修改 `SightSystem` 可能引入新的 bug | 逐步修改，确保每个修改都有测试覆盖 |
| 测试可能需要更新以对齐新的实现 | 仔细分析测试失败原因，确保修改后测试通过 |
| 修改可能影响其他功能 | 运行所有测试，确保没有引入新的失败 |

---

## 结论

修复 `SightSystem` 相关的 7 个失败测试是**必要的**，这些测试覆盖了 `SightSystem` 的核心功能（camp sight、special sight、owner-only 对象）。通过修复这些测试，可以确保 `SightSystem` 的可见性控制正常工作，对齐 C++ 设计，提高代码质量。
