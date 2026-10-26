# cssight-isinsight-integration Specification

## Purpose

把 `ISSightLight.isInSight()` 接入 `CssSightMgr.doSightDiff()` 主链：通过 `SightContext` 传参、用 `Sight.isInSight()` 判定可见性，对齐 C++ `CSSight::IsInSight()` 遍历光源判定的行为。

## Requirements


### Requirement: CssSightMgr 支持 SightContext 参数传递

`CssSightMgr.tick()` SHALL 创建 `SightContext` 实例，并传递到 `doSightDiff()` 方法。

#### Scenario: tick() 创建 SightContext 并传递到 doSightDiff()
- **WHEN** `CssSightMgr.tick()` 被调用
- **THEN** 创建 `SightContext` 实例
- **AND** 将 `SightContext` 作为参数传递到 `doSightDiff()`

---

### Requirement: doSightDiff() 使用 Sight.isInSight() 判定可见性

`CssSightMgr.doSightDiff()` SHALL 调用 `Sight.isInSight(SightContext ctx, ISSightObject pObject)` 判定对象是否可见，替代直接坐标计算。

#### Scenario: doSightDiff() 判定对象可见性
- **WHEN** `doSightDiff()` 需要判定对象 `pObject` 是否对 `sight` 可见
- **THEN** 调用 `sight.isInSight(ctx, pObject)`
- **AND** 如果返回 `true`，则判定为可见

#### Scenario: lightSet 为空时的 fallback
- **WHEN** `sight.lightSet` 为空
- **THEN** 使用原有坐标计算逻辑判定可见性（保证兼容性）

---

### Requirement: CssSightMgr 提供光源管理公共方法

`CssSightMgr` SHALL 提供 `addSightLight`/`removeSightLight` 公共方法，供外部注册/注销光源。

#### Scenario: 注册光源
- **WHEN** 调用 `CssSightMgr.addSightLight(SightKey key, ISSightLight light)`
- **THEN** 找到对应的 `Sight` 实例
- **AND** 调用 `sight.addSightLight(light)` 将光源添加到 `lightSet`

#### Scenario: 注销光源
- **WHEN** 调用 `CssSightMgr.removeSightLight(SightKey key, ISSightLight light)`
- **THEN** 找到对应的 `Sight` 实例
- **AND** 调用 `sight.removeSightLight(light)` 将光源从 `lightSet` 移除

---

### Requirement: Sight.isInSight() 对齐 C++ CSSight::IsInSight()

`CssSightMgr.Sight.isInSight(SightContext ctx, ISSightObject pObject)` SHALL 对齐 C++ `CSSight::IsInSight(ISSightObject* pSObject)` 的逻辑。

#### Scenario: 遍历所有光源判定可见性
- **WHEN** `sight.isInSight(ctx, pObject)` 被调用
- **THEN** 遍历 `lightSet` 中的所有 `ISSightLight` 实例
- **AND** 对每个 `light`，调用 `light.isInSight(x, y, ctx)`（`x`/`y` 为 `pObject` 的坐标）
- **AND** 如果任一 `light.isInSight()` 返回 `true`，则 `sight.isInSight()` 返回 `true`

#### Scenario: 无 watcher 时返回 false
- **WHEN** `sight.hasWatcher()` 返回 `false`
- **THEN** `sight.isInSight()` 返回 `false`

#### Scenario: OB 类型 sight 具有全视野
- **WHEN** `sight.sightType == SightType.OB`
- **THEN** `sight.isInSight()` 返回 `true`（无需遍历光源）

---

### Requirement: ISSightLight.isInSight() 坐标转换正确

`ISSightLight.isInSight(double x, double y, SightContext ctx)` SHALL 正确实现圆形判定逻辑，并正确处理坐标转换（C++ Y → Java Z）。

#### Scenario: 坐标转换正确
- **WHEN** C++ 代码使用 `GetSightPosY()` 获取 Y 坐标
- **THEN** Java 代码使用 `getSightZ()` 获取 Z 坐标（对应 C++ 的 Y）

#### Scenario: 圆形判定逻辑正确
- **WHEN** 调用 `ISSightLight.isInSight(x, y, ctx)`
- **THEN** 计算 `diffX = getSightX(ctx) - x`
- **AND** 计算 `diffY = getSightZ(ctx) - y`
- **AND** 计算 `lightDist = getLightDistance(ctx)`
- **AND** 如果 `diffX * diffX + diffY * diffY < lightDist * lightDist`，返回 `true`
- **AND** 否则返回 `false`
