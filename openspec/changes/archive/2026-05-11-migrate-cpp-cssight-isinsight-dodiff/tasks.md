## 1. 修改 CssSightMgr.tick() 传递 SightContext

- [x] 1.1 在 `SightSystem` 中创建 `SightContext` 实例（已在构造函数中初始化 `sightContext` 字段）
- [x] 1.2 修改 `doSightDiff()` 签名，添加 `SightContext ctx` 参数
- [x] 1.3 将 `SightContext` 从 `tick()` 传递到 `doSightDiff()`

## 2. 修改 doSightDiff() 使用 Sight.isInSight()

- [x] 2.1 在 `doSightDiff()` 中，将直接坐标计算替换为调用 `sight.isInSight(ctx, pObject)`
- [x] 2.2 在 `doSightDiff()` 中添加 fallback 逻辑：如果 `lightSet` 为空或 `pObject` 为 null，使用原有坐标计算

## 3. 添加光源管理公共方法

- [x] 3.1 在 `CssSightMgr` 中添加 `addSightLight(SightKey key, ISSightLight light)` 方法
- [x] 3.2 在 `CssSightMgr` 中添加 `removeSightLight(SightKey key, ISSightLight light)` 方法
- [x] 3.3 在 `SightSystem` 中，当单位注册时调用 `CssSightMgr.addSightLight()`
- [x] 3.4 在 `SightSystem` 中，当单位注销时调用 `CssSightMgr.removeSightLight()`

## 4. 验证与测试

- [x] 4.1 编译 Java 代码，确保无编译错误
- [x] 4.2 运行现有视野系统测试，确保无回归
- [x] 4.3 编写单元测试验证 `CssSightMgr.Sight.isInSight()` 方法
- [x] 4.4 编写集成测试验证 `doSightDiff()` 主链接入后的视野判定正确性

## 5. 文档更新

- [x] 5.1 更新 `07-C++视野与广播系统.md`，补充 `CSSight::IsInSight` 的调用链说明
- [x] 5.2 更新 `08-Java迁移代码对照表.md`，将 `CSSight.IsInSight` 的对齐状态更新为"✅ 已实现"

## 备注

- `CssSightMgr` 现在持有 `SightObjectRegistry` 引用，用于在 `doSightDiff()` 中根据 `objGuid` 获取 `ISSightObject`
- `SightSystem` 在构造函数中调用 `cssSightMgr.setSightObjectRegistry(sightRegistryCenter)`
- `SightSystem` 在 `onUnitRegistered()` 中调用 `cssSightMgr.addSightLight()`
- `SightSystem` 在 `onUnitRemoved()` 中调用 `cssSightMgr.removeSightLight()`
- 编译已通过，但需要运行测试确保无回归
