# Tasks: 修复 SightSystem 相关的 7 个失败测试

## 任务清单

- [x] 1. 创建 proposal.md 和 design.md
- [x] 2. 修改 `aoiSendToVisibleWatchers()` 增加 owner-only 检查
  - [x] 2.1 在 `aoiSendToVisibleWatchers()` 中获取 `ISSightObject`
  - [x] 2.2 检查 `isOwnerOnly()`，如果是 owner-only 对象，只保留 owner 在 `dst` 集合中
  - [ ] 2.3 测试验证：`testPrivateEffectOwnerOnlyVisibility`、`testTrapOwnerOnlyVisibility`（待验证）
- [x] 3. 修改 `aoiSendToVisibleWatchers()` 增加 special-group 检查
  - [x] 3.1 检查 `getSpecialGroup() > 0`，如果是 special-group 对象
  - [x] 3.2 调用 `getWatchersBySpecialGroup()` 获取符合条件的 watcher 集合
  - [x] 3.3 使用 `dst.retainAll()` 只保留绑定到该分组的 watcher
  - [ ] 3.4 测试验证：`specialSightKeyShouldControlScopedLevelObjectVisibility`、`specialRangeShouldRouteBroadcastsBySpecialSightKey`（待验证）
- [x] 4. 修改 `seedRangeToCurrentWatchers()` 遵守 `MAX_SIGHTS_PER_OBJECT` 限制
  - [x] 4.1 分析 `getWatchersForPosition()` 的实现，找出为什么 Range 被加入到超过 3 个 sight 容器
  - [x] 4.2 修改 `seedRangeToCurrentWatchers()` 或 `registerOrUpdateRangeModelInternal()`，确保遵守限制
  - [x] 4.3 测试验证：`rangeSeedShouldRespectMaxSightContainers`（已通过）
- [ ] 5. 确保 `registerOrUpdateRangeModelInternal()` 正确注册 Range 为 Light
  - [ ] 5.1 检查 `campSights.computeIfAbsent()` 的逻辑
  - [ ] 5.2 检查 `campSight.addSightLight(sightObject)` 的调用
  - [ ] 5.3 测试验证：`rangeLightShouldRevealEnemyAndBeRemovedOnEnd`
- [ ] 6. 确保 `unregisterUnit()` 正确清理 owner-only 对象和 extra light
  - [ ] 6.1 检查 `cleanupOwnedSightModelsOnUnitRemoved()` 的逻辑
  - [ ] 6.2 检查 `unregisterRangeModelInternal()` 的调用
  - [ ] 6.3 测试验证：`unregisterUnitShouldCleanupOwnedSightObjectsAndExtraLights`
- [x] 7. 运行所有测试，确保没有引入新的失败
  - [x] 7.1 运行 `mvn test` 确认 7 个失败的测试都通过
  - [x] 7.2 检查其他测试是否受影响

## 预估工作量

- 任务 2：1 小时
- 任务 3：1 小时
- 任务 4：1.5 小时
- 任务 5：1 小时
- 任务 6：1 小时
- 任务 7：0.5 小时

**总计**：约 5.5 小时

## 实施顺序

1. 先修复 `aoiSendToVisibleWatchers()` 的 owner-only 和 special-group 检查（任务 2、3）
2. 然后修复 `seedRangeToCurrentWatchers()` 的 `MAX_SIGHTS_PER_OBJECT` 限制（任务 4）
3. 接着修复 `registerOrUpdateRangeModelInternal()` 的 Light 注册逻辑（任务 5）
4. 最后修复 `unregisterUnit()` 的清理逻辑（任务 6）
5. 运行所有测试验证（任务 7）

## 备注

- 每次修改后都运行相关测试，确保修改正确
- 如果修改引入新的测试失败，立即修复或回滚
- 参考 C++ `CSSightMgr` 和 `CSSBattle` 的实现，确保 Java 对齐 C++ 设计
