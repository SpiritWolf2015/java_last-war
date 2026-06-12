## Context

Java 场景服务器的 `ISSightLight` 接口目前缺少 `isInSight(x, y, ctx)` 默认方法。该方法在 C++ 侧是活跃使用的核心逻辑：

- C++ `ISSightLight::IsInSight(float x, float y)` 是一个非虚方法，在基类中实现圆形视野判定
- 被 `CSSight::IsInSight(ISSightObject* pSObject)` 调用：`pLight->IsInSight(pSObject->GetSightPosX(), pSObject->GetSightPosY())`
- Java 侧之前误判为死代码并删除了该方法，现需恢复

此外，Java 侧对应的 `Sight` 类（即 `CSSight` 的 Java 迁移类）需要补齐遍历光源并调用 `isInSight()` 的逻辑。

## Goals / Non-Goals

**Goals:**

1. 恢复 `ISSightLight.java` 接口中的 `default boolean isInSight(double x, double y, SightContext ctx)` 方法
2. 在 Java 侧对应的 `Sight` 类中补齐 `isInSight(ISSightObject pObject)` 方法，遍历光源集合并调用 `pLight.isInSight(x, y, ctx)`
3. 更正文档中关于 `ISSightLight::IsInSight` 的"死代码"误述

**Non-Goals:**

- 不修改 `CSSightLight`（确认为死代码，Java 侧不移植）
- 不修改 `CSSightTool`（确认为死代码，Java 侧不移植）
- 不改动 `ISSightLight` 接口的其他方法

## Decisions

### 决策 1：`isInSight` 放在 `ISSightLight` 接口还是实现类？

**选择**：放在 `ISSightLight` 接口中作为 `default` 方法

**理由**：
- C++ 侧 `IsInSight` 是定义在 `ISSightLight` 基类中的非虚方法，所有子类共享同一份实现
- Java 的 `default` 方法语义与 C++ 非虚方法最接近
- 所有实现类无需重复编写相同的圆形判定逻辑

**替代方案（否决）**：
- 放在工具类中（如 `SightTool`）→ 割裂了接口与实现的语义联系，不推荐
- 放在每个实现类中 → 重复代码，违背 DRY 原则

### 决策 2：Java `Sight` 类中 `isInSight` 方法的实现方式

**选择**：在 Java 对应的 `Sight` 类中实现 `isInSight(SightContext ctx, ISSightObject pObject)` 方法

**理由**：
- C++ 侧 `CSSight::IsInSight(ISSightObject* pSObject)` 遍历 `m_sightLishtMap`（即 `hash_set<ISSightLight*>`）
- Java 侧应有对应的光源集合（如 `Set<ISSightLight>`），遍历并对每个光源调用 `isInSight(x, y, ctx)`

**注意**：需先确认 Java 侧 `Sight` 对应类的实际名称和结构（可能是 `CssSight` 或类似名称）

### 决策 3：C++ `Y` 坐标对应 Java `Z` 坐标

**选择**：Java 侧参数名用 `y`，但内部实现用 `getSightZ(ctx)` 获取对应 C++ `GetSightY()` 的值

**理由**：C++ 使用 X/Y 平面坐标，Java 使用 X/Z 平面坐标（Y 是高度轴）。`ISSightLight.getSightZ(ctx)` 对应 C++ `GetSightY()`

## Risks / Trade-offs

**[风险 1] Java 侧 `Sight` 对应类可能尚未实现或名称不同**
→ **缓解**：先搜索 Java 代码库确认类名，若尚未实现则先创建骨架类

**[风险 2] `ISSightLight.isInSight()` default 方法与实现类的 `getSightX/Z/lightDistance` 方法签名不匹配**
→ **缓解**：确保 `ISSightLight` 接口中 `getSightX(ctx)`、`getSightZ(ctx)`、`getLightDistance(ctx)` 方法签名与 default 方法中的调用一致

**[风险 3] 圆形判定边界条件（`<` vs `<=`）**
→ **缓解**：严格遵循 C++ 实现：`diffX*diffX + diffY*diffY < rHoh`（严格小于，边界上返回 false）
