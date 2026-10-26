# issightlight-isinsight-migration Specification

## Purpose

约定 `ISSightLight.isInSight(x, y, ctx)` 默认方法与 Java 侧 `Sight.isInSight()` 的圆形判定实现，对齐 C++ `ISSightLight::IsInSight` / `CSSight::IsInSight` 的坐标语义（Java 用 Z 对应 C++ 的 Y）。

## Requirements


### Requirement: ISSightLight.isInSight 默认方法

`ISSightLight` 接口 SHALL 提供 `default boolean isInSight(double x, double y, SightContext ctx)` 方法（对应 C++ `ISSightLight::IsInSight(x, y)`）。

`isInSight(x, y, ctx)` 方法 SHALL 使用圆形判定逻辑：

1. 计算 `diffX = getSightX(ctx) - x`
2. 计算 `diffY = getSightZ(ctx) - y`（注意：Java 用 Z 对应 C++ 的 Y）
3. 如果 `diffX > lightDist` 或 `diffX < -lightDist` 或 `diffY > lightDist` 或 `diffY < -lightDist`，返回 `false`
4. 计算 `rHoh = lightDist * lightDist`
5. 返回 `diffX * diffX + diffY * diffY < rHoh`

#### Scenario: 点在视野内

- **WHEN** 光源坐标为 (0, 0)，视野半径为 10.0，调用 `isInSight(3.0, 4.0, ctx)`
- **THEN** 系统 SHALL 返回 `true`（因为 3² + 4² = 25 < 10² = 100）

#### Scenario: 点在视野外

- **WHEN** 光源坐标为 (0, 0)，视野半径为 5.0，调用 `isInSight(10.0, 0.0, ctx)`
- **THEN** 系统 SHALL 返回 `false`（因为 10 > 5，快速剔除）

#### Scenario: 点在视野边界上

- **WHEN** 光源坐标为 (0, 0)，视野半径为 5.0，调用 `isInSight(3.0, 4.0, ctx)`
- **THEN** 系统 SHALL 返回 `false`（因为 3² + 4² = 25 = 5²，严格小于才返回 true）

**注意**：根据 C++ 实现，`diffX*diffX + diffY*diffY < rHoh` 是严格小于，点在边界上返回 false。

---

### Requirement: Sight.isInSight 方法（Java 侧对应 C++ CSSight::IsInSight）

Java 侧对应 C++ `CSSight` 的类（暂称 `Sight`）SHALL 提供 `boolean isInSight(SightContext ctx, ISSightObject pObject)` 方法（对应 C++ `CSSight::IsInSight(ISSightObject* pSObject)`）。

`isInSight(ctx, pObject)` 方法 SHALL 实现以下逻辑：

1. 如果没有 Watcher（`!hasWatcher(ctx)`），返回 `false`
2. 如果是 OB 类型视野（`sightType == OB`），返回 `true`
3. 如果 `pObject.isInvisible(ctx)` 返回 `true`，返回 `false`
4. 遍历所有光源（`ISSightLight` 集合）：
   - 对每个光源 `pLight`，调用 `pLight.isInSight(pObject.getSightPosX(ctx), pObject.getSightPosZ(ctx), ctx)`
   - 如果任一光源返回 `true`，则整体返回 `true`
5. 所有光源都不在视野内，返回 `false`

#### Scenario: 对象在视野内

- **WHEN** 存在光源 `pLight`，且 `pLight.isInSight(x, z, ctx)` 返回 `true`
- **THEN** `isInSight(ctx, pObject)` SHALL 返回 `true`

#### Scenario: 没有 Watcher

- **WHEN** `hasWatcher(ctx)` 返回 `false`
- **THEN** `isInSight(ctx, pObject)` SHALL 返回 `false`

#### Scenario: OB 类型视野

- **WHEN** `sightType == OB`
- **THEN** `isInSight(ctx, pObject)` SHALL 返回 `true`（OB 具有全视野）

---

### Requirement: 文档更正

系统 SHALL 更正 `07-C++视野与广播系统.md` 中关于 `ISSightLight::IsInSight` 的说明：

1. 将 `ISSightLight::IsInSight` 标注为**活跃使用**（而非死代码）
2. 补充调用点说明：`CSSight::IsInSight(ISSightObject* pSObject)` 中通过 `pLight->IsInSight(pSObject->GetSightPosX(), pSObject->GetSightPosY())` 调用
3. 补充间接调用点：`CSSightMgr::AddWatcherAndCheck()`、`CSSightMgr::AddSightObject()`、`CSSightMgr::CheckObjectInSight()` 均间接调用此方法

系统 SHALL 更新 `08-Java迁移代码对照表.md`，将 `ISSightLight.IsInSight` 的对齐状态标记为"✅ 已实现（default 方法）"。

#### Scenario: 文档更正完整

- **WHEN** 查看 `07-C++视野与广播系统.md`
- **THEN** 系统 SHALL 包含 `ISSightLight::IsInSight` 的活跃使用说明和调用点分析

#### Scenario: 迁移对照表更新

- **WHEN** 查看 `08-Java迁移代码对照表.md`
- **THEN** 系统 SHALL 包含 `ISSightLight.IsInSight` 的 Java 对齐状态为"✅ 已实现"
