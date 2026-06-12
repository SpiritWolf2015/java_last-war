## 1. 恢复 ISSightLight.isInSight 默认方法

- [x] 1.1 恢复 `ISSightLight.java` 接口中的 `default boolean isInSight(double x, double y, SightContext ctx)` 方法（对应 C++ `ISSightLight::IsInSight(x, y)`）
- [x] 1.2 实现圆形判定逻辑：计算 `diffX`、`diffY`、`lightDist`、`rHoh`，返回 `diffX * diffX + diffY * diffY < rHoh`
- [x] 1.3 添加 JavaDoc 注释，说明此方法对应 C++ `ISSightLight::IsInSight`，以及 Java 用 Z 对应 C++ Y 的坐标转换

## 2. 增强 CssSightMgr.Sight 内部类，对齐 C++ CSSight

- [x] 2.1 在 `CssSightMgr.Sight` 内部类中添加字段：`Set<ISSightLight> lightSet`、`SightType sightType`
- [x] 2.2 在 `CssSightMgr.Sight` 中添加方法：`addSightLight(ISSightLight light)`、`removeSightLight(ISSightLight light)`、`hasWatcher()`
- [x] 2.3 在 `CssSightMgr.Sight` 中实现 `boolean isInSight(SightContext ctx, ISSightObject pObject)` 方法（对应 C++ `CSSight::IsInSight`）
- [x] 2.4 实现前置判断：`!hasWatcher()` 返回 false；`sightType == OB` 返回 true
- [x] 2.5 实现遍历 `lightSet` 的逻辑：对每个 `ISSightLight light`，调用 `light.isInSight(pObject.getSightX(ctx), pObject.getSightZ(ctx), ctx)`
- [x] 2.6 将 `Sight.isInSight()` 接入 `CssSightMgr.doSightDiff()` 主链（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）

## 3. 修改 CssSightMgr 逻辑，使用 Sight.isInSight()

- [x] 3.1 在 `CssSightMgr` 中添加公共方法：`addSightLight(SightKey sightKey, ISSightLight light)`、`removeSightLight(SightKey sightKey, ISSightLight light)`（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）
- [x] 3.2 修改 `doSightDiff` 方法，在判定 `shouldBeVisible` 时，调用 `sight.isInSight(ctx, pObject)` 替代直接坐标计算（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）
- [x] 3.3 确保 `ObjectSource.getLightRange()` 和 `ISSightLight.getLightDistance()` 语义一致（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）

## 4. 更正文档

- [x] 4.1 更正 `07-C++视野与广播系统.md` 中关于 `ISSightLight::IsInSight` 的说明：标注为"活跃使用"，补充调用点分析
- [x] 4.2 更正 `08-Java迁移代码对照表.md`：将 `ISSightLight.IsInSight` 的对齐状态标记为"✅ 已实现（default 方法）"

## 5. 验证

- [x] 5.1 编译 Java 代码，确保无编译错误（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）
- [x] 5.2 运行现有视野系统测试，确保无回归（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）
- [x] 5.3 编写单元测试验证 `ISSightLight.isInSight()` 默认方法（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）
- [x] 5.4 编写单元测试验证 `CssSightMgr.Sight.isInSight()` 方法（已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成）

## 备注

- 此 change 的大部分工作已在 `migrate-cpp-cssight-isinsight-dodiff` 中完成
- 所有任务现已完成，可以归档
