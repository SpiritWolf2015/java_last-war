## Context

当前 Java 侧视野系统的状态：
- `ISSightLight.java` 接口已恢复 `default boolean isInSight(double x, double y, SightContext ctx)` 方法，对应 C++ `ISSightLight::IsInSight(float x, float y)`
- `CssSightMgr.java` 的 `Sight` 内部类已增强，添加了 `lightSet`、`sightType` 字段和 `isInSight(SightContext ctx, ISSightObject pObject)` 方法
- 但 `CssSightMgr.doSightDiff()` 主链仍使用直接坐标计算判定可见性，未调用 `ISSightLight.isInSight()`

C++ 侧对应逻辑：
- `CSSight::IsInSight(ISSightObject* pSObject)` 遍历 `m_sightLishtMap` 中的所有光源，调用 `pLight->IsInSight(pObject->GetSightPosX(), pObject->GetSightPosY())`
- `CSSightMgr::CheckObjectInSight(CSSight* pSight, ISSightObject* pSObject)` 调用 `pSight->IsInSight(pObject)` 判定可见性变化

约束：
- 需要保持与现有 `CssSightMgr` 算法的兼容性
- `SightContext` 需要被创建并传递到 `doSightDiff()`
- 需要支持 `addSightLight`/`removeSightLight` 公共方法供外部注册/注销光源

## Goals / Non-Goals

**Goals:**
- 将 `ISSightLight.isInSight()` 接入 `CssSightMgr.doSightDiff()` 主链
- 使 Java 侧视野判定逻辑与 C++ `CSSight::IsInSight` 对齐
- 保持现有测试用例通过，无回归

**Non-Goals:**
- 不修改 `ISSightLight.java` 接口（已完成）
- 不重构 `CssSightMgr` 的整体架构（只修改可见性判定部分）
- 不添加新功能（只做对齐）

## Decisions

### 1. 如何传递 SightContext 到 doSightDiff()

**决策**：在 `CssSightMgr.tick()` 中创建 `SightContext` 实例，并传递到 `doSightDiff()`。

**理由**：
- `tick()` 是入口点，在这里创建 `SightContext` 符合单一职责原则
- 不需要修改 `SightSystem` 或其他调用层
- `SightContext` 可以持有当前 tick 的上下文信息（如时间、战斗世界等）

**替代方案**：
- 在 `SightSystem` 中创建 `SightContext` 并传递到 `CssSightMgr.tick()` → 需要修改更多上层代码
- 使用 ThreadLocal 存储 `SightContext` → 增加复杂性，可能引入并发问题

### 2. 如何修改 doSightDiff() 中的可见性判定逻辑

**决策**：在 `doSightDiff()` 中，将直接坐标计算替换为调用 `sight.isInSight(ctx, pObject)`。

**理由**：
- 对齐 C++ `CSSight::IsInSight()` 的调用方式
- `Sight` 内部类已提供 `isInSight()` 方法，直接使用即可
- 保留原有逻辑作为 fallback（如果 `lightSet` 为空，则使用原有坐标计算）

**实现步骤**：
1. 修改 `doSightDiff()` 签名，添加 `SightContext ctx` 参数
2. 在判定 `shouldBeVisible` 时，调用 `sight.isInSight(ctx, pObject)`
3. 如果 `lightSet` 为空，fallback 到原有坐标计算（保证兼容性）

### 3. 如何管理 lightSet（光源集合）

**决策**：在 `CssSightMgr` 中添加公共方法 `addSightLight`/`removeSightLight`，供 `SightSystem` 或其他类调用。

**理由**：
- 符合 C++ 的设计：`CSSightMgr::AddSightLight()`/`CSSightMgr::RemoveSightLight()` 管理光源
- 外部可以灵活注册/注销光源
- `Sight` 内部类的 `addSightLight`/`removeSightLight` 方法是 package-private，供 `CssSightMgr` 调用

**实现步骤**：
1. 在 `CssSightMgr` 中添加 `addSightLight(SightKey key, ISSightLight light)` 方法
2. 在 `CssSightMgr` 中添加 `removeSightLight(SightKey key, ISSightLight light)` 方法
3. 在 `SightSystem` 中，当单位注册/注销时，调用 `CssSightMgr.addSightLight()`/`removeSightLight()`

## Risks / Trade-offs

### Risk 1: SightContext 创建开销
- **Risk**: 每个 tick 都创建新的 `SightContext` 实例，可能增加 GC 压力
- **Mitigation**: `SightContext` 是轻量级对象，只持有引用，不持有大量数据。可以考虑对象池化，但初期不需要优化

### Risk 2: lightSet 为空的边界情况
- **Risk**: 如果 `lightSet` 为空，`sight.isInSight()` 永远返回 false，导致所有对象都不可见
- **Mitigation**: 在 `sight.isInSight()` 中添加 fallback 逻辑：如果 `lightSet` 为空，使用原有坐标计算

### Risk 3: 坐标转换错误（C++ Y → Java Z）
- **Risk**: C++ 使用 Y 坐标，Java 使用 Z 坐标，可能在转换时出错
- **Mitigation**: 在 `ISSightLight.isInSight()` 的 JavaDoc 中明确说明坐标转换规则；编写单元测试验证坐标转换正确性

## Open Questions

1. **Q**: `SightContext` 应该包含哪些信息？
   - **A**: 目前只需要作为一个标记接口，未来可以扩展（如添加当前时间、战斗世界引用等）

2. **Q**: 是否需要在 `CssSightMgr.tick()` 之外的地方也创建 `SightContext`？
   - **A**: 目前不需要，`tick()` 是唯一的入口点。如果未来有其他入口点，再考虑抽象 `SightContext` 的创建

3. **Q**: 如何处理 `ISSightObject.isInvisibleTo()` 方法？
   - **A**: 暂时不在 `Sight.isInSight()` 中调用，保持与现有逻辑一致。未来如果需要，再添加
