## 1. 新增 `SightSystem.addSightObject(ISSightObject obj)` 方法

- [x] 1.1 在 `SightSystem.java` 中添加 `addSightObject(ISSightObject obj)` 方法签名
- [x] 1.2 实现遍历所有 `CssSight`（通过 `cssSightMgr.getSightList()`）
- [x] 1.3 实现可见性判断：`obj.isInSightContainer(sight, ctx)` 或 `sight.isInSight(ctx, obj)`
- [x] 1.4 实现向可见观察者发送 Appear 消息：调用 `obj.onAppearInSight(watcherGuid, ctx)`
- [x] 1.5 实现将对象注册到 `sightRegistryCenter`
- [x] 1.6 添加空值检查：`obj == null` 时直接返回
- [x] 1.7 添加方法注释，说明对齐 C++ `CSSightMgr::AddSightObject`

## 2. 新增 `SightSystem.removeSightObject(ISSightObject obj)` 方法

- [x] 2.1 在 `SightSystem.java` 中添加 `removeSightObject(ISSightObject obj)` 方法签名
- [x] 2.2 实现从 `sightRegistryCenter` 获取对象可见的 sight 集合
- [x] 2.3 实现对每个可见 sight，先发送子对象 Disappear，再发送父对象 Disappear
- [x] 2.4 实现将对象从 `sightRegistryCenter` 注销
- [x] 2.5 添加空值检查：`obj == null` 时直接返回
- [x] 2.6 添加方法注释，说明对齐 C++ `CSSightMgr::RemoveSightObject`

## 3. 修改单位进入/离开战场逻辑

- [x] 3.1 在 `SightSystem.onUnitRegistered()` 中，调用 `addSightObject()`（对齐 C++ `EnterBattle`）
- [x] 3.2 在调用 `addSightObject` 之前，先调用 `addSightLight`（如果有光源）
- [x] 3.3 在 `SightSystem.onUnitRemoved()` 中，调用 `removeSightObject()`（对齐 C++ `LeaveBattle`）
- [x] 3.4 在调用 `removeSightObject` 之后，再调用 `removeSightLight`（如果有光源）
- [x] 3.5 添加注释，说明对齐 C++ `EnterBattle` / `LeaveBattle` 的调用顺序

## 4. 修改 `RangeSightObject` 生命周期

- [x] 4.1 在 `SightSystem.registerOrUpdateRangeModelInternal()` 中，调用 `addSightObject()`（对齐 C++ `CSSSkillEffect_Range::Begin`）
- [x] 4.2 在 `SightSystem.unregisterRangeModelInternal()` 中，调用 `removeSightObject()`（对齐 C++ `CSSSkillEffect_Range::End`）
- [x] 4.3 添加注释，说明对齐 C++ `CSSSkillEffect_Range::Begin/End` 的调用逻辑

## 5. 增强 `SightObjectRegistry`（原 `SightRegistryCenter`）

> 注意：实际接口名为 `SightObjectRegistry`（不是 `SightRegistryCenter`）

- [x] 5.1 确认 `SightObjectRegistry` 接口中已有 `registerObject(ISSightObject obj)` 方法
- [x] 5.2 确认 `DefaultSightObjectRegistry` 中已实现 `registerObject`，维护 `objGuid -> ISSightObject` 映射
- [x] 5.3 确认 `SightObjectRegistry` 接口中已有 `unregisterObject(long objGuid)` 方法
- [x] 5.4 确认 `DefaultSightObjectRegistry` 中已实现 `unregisterObject`，从映射中移除
- [x] 5.5 确认 `SightObjectRegistry` 中已有 `getObject(long objGuid)` 方法，用于获取已注册的对象

## 6. 添加单元测试

- [x] 6.1 创建测试类 `AddSightObjectCallTest.java`
- [x] 6.2 添加测试方法：`testAddSightObjectWhenSightExists`（验证 sight 存在时注册对象并发送 Appear）
- [x] 6.3 添加测试方法：`testAddSightObjectWhenSightNotExists`（验证 sight 不存在时不发送 Appear）
- [x] 6.4 添加测试方法：`testAddSightObjectWithNull`（验证 `obj == null` 时的边界情况）
- [x] 6.5 添加测试方法：`testRemoveSightObjectWhenRegistered`（验证已注册对象注销并发送 Disappear）
- [x] 6.6 添加测试方法：`testRemoveSightObjectWhenNotRegistered`（验证未注册对象调用时不抛出异常）
- [x] 6.7 添加测试方法：`testAddSightObjectVisibilityCheck`（验证可见性判断逻辑）

## 7. 更新文档

- [x] 7.1 创建新文档 `details/07.4.2-视野系统-AddSightObject函数分析与Java实现.md`，记录 `AddSightObject` / `RemoveSightObject` 调用链分析
- [x] 7.2 更新 `details/07.4.2-视野系统-AddSightObject函数分析与Java实现.md`，记录 C++ 调用点与 Java 调用点的对应关系（调用点对应表）

---

## 实施总结

**完成时间**：2026-06-01

**实施内容**：
1. 在 `SightSystem.java` 中添加 `addSightObject()` 和 `removeSightObject()` 方法
2. 修改 `CssSight.java`，将 `hasWatcher()`、`isInSight()`、`getWatchers()` 改为 `public`
3. 修改 `SightSystem.onUnitRegistered()` 调用 `addSightObject()`
4. 修改 `SightSystem.onUnitRemoved()` 调用 `removeSightObject()`
5. 修改 `SightSystem.registerOrUpdateRangeModelInternal()` 调用 `addSightObject()`
6. 修改 `SightSystem.unregisterRangeModelInternal()` 调用 `removeSightObject()`
7. 创建单元测试 `AddSightObjectCallTest.java`（7个测试方法）
8. 创建文档 `07.4.2-视野系统-AddSightObject函数分析与Java实现.md`

**测试结果**：7个测试全部通过 ✅

**对齐确认**：
- C++ `CSSightMgr::AddSightObject` ↔ Java `SightSystem.addSightObject()` ✅
- C++ `CSSightMgr::RemoveSightObject` ↔ Java `SightSystem.removeSightObject()` ✅
- C++ `CSSBattle::EnterBattle` ↔ Java `SightSystem.onUnitRegistered()` ✅
- C++ `CSSBattle::LeaveBattle` ↔ Java `SightSystem.onUnitRemoved()` ✅
- C++ `CSSSkillEffect_Range::Begin` ↔ Java `SightSystem.registerOrUpdateRangeModelInternal()` ✅
- C++ `CSSSkillEffect_Range::End` ↔ Java `SightSystem.unregisterRangeModelInternal()` ✅
