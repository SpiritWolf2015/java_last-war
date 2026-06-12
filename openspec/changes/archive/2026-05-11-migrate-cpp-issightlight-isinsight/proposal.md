## Why

Java 场景服务器的 `ISSightLight` 接口目前缺少 `isInSight(x, y, ctx)` 默认方法。C++ 侧 `ISSightLight::IsInSight(float x, float y)` 是活跃使用的核心方法，在 `CSSight::IsInSight(ISSightObject* pSObject)` 中通过 `pLight->IsInSight(pSObject->GetSightPosX(), pSObject->GetSightPosY())` 被调用，用于判断坐标点是否在视野光源的圆形范围内。

Java 侧之前删除了此方法的默认实现（误判为死代码），导致 `ISSightLight` 接口与 C++ 不对齐，且视野判定逻辑无法被 `CSSight` 对应类调用。

## What Changes

- **恢复** `ISSightLight.java` 接口中的 `default boolean isInSight(double x, double y, SightContext ctx)` 方法（对应 C++ `ISSightLight::IsInSight(x, y)` 的圆形判定逻辑）
- **新增** Java 侧调用 `isInSight()` 的逻辑：在 Java 对应的 `Sight` 类中，遍历光源集合并对每个 `ISSightLight` 调用 `isInSight(x, y, ctx)`（对应 C++ `CSSight::IsInSight` 中的 `pLight->IsInSight(...)`）
- **补充文档** `07-C++视野与广播系统.md`，更正此前误写的"死代码"说明，标注 `ISSightLight::IsInSight` 的真实调用情况
- **更新** `08-Java迁移代码对照表.md`，将 `ISSightLight.IsInSight` 的对齐状态标记为"已实现"

## Capabilities

### New Capabilities

- `issightlight-isinsight-migration`: 恢复 `ISSightLight.isInSight()` 默认方法，并在 Java `Sight` 对应类中补齐调用逻辑，使 Java 视野系统的底层判定能力与 C++ 对齐

### Modified Capabilities

（无已有 spec 需要修改）

## Impact

- **代码**：`ISSightLight.java` 接口（恢复 `isInSight` 默认方法）；Java 侧 `Sight` 对应类（新增遍历光源并调用 `isInSight` 的逻辑）
- **文档**：`07-C++视野与广播系统.md`、`08-Java迁移代码对照表.md`
- **依赖**：无新增外部依赖
