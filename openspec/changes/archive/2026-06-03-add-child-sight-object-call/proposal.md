## Why

C++ `CSSightMgr` 通过 `AddChildSightObject` / `RemoveChildSightObject` 管理子视野对象（Buff 效果、被动技能、链接效果），这些子对象不独立计算视野，而是跟随父对象的可见性。Java `SightSystem` 当前缺少此功能，导致 Buff/被动技能/链接效果无法在视野系统中正确显示/消失。

## What Changes

- 在 `SightSystem.java` 中添加 `addChildSightObject(ISSightObject father, ISSightObject child)` 方法（对齐 C++ `CSSightMgr::AddChildSightObject`）
- 在 `SightSystem.java` 中添加 `removeChildSightObject(ISSightObject father, ISSightObject child)` 方法（对齐 C++ `CSSightMgr::RemoveChildSightObject`）
- 增强 `SightObjectRegistry` 以跟踪每个父对象的子对象集合
- 修改 `CssSightMgr` 维护子对象映射关系
- 修改 `CSSSkillEffect_Buf` Java 等价类，在 `Begin()` 中调用 `addChildSightObject`，在 `End()` 中调用 `removeChildSightObject`
- 修改 `CSSPassiveSkill` Java 等价类，在 `OnAdd()` 中调用 `addChildSightObject`，在 `OnRemove()` 中调用 `removeChildSightObject`
- 修改 `CSSSkillEffect_Link` Java 等价类，在 `Begin()` 中调用 `addChildSightObject`，在 `End()` 中调用 `removeChildSightObject`

## Capabilities

### New Capabilities

- `child-sight-object-management`: 管理视野系统中的子视野对象（Buff、被动技能、链接效果），使其跟随父对象的可见性

### Modified Capabilities

<!-- 无现有 capability 的需求变更，此为全新功能 -->

## Impact

- **`SightSystem.java`**：新增 `addChildSightObject()` / `removeChildSightObject()` 方法
- **`SightObjectRegistry.java`** / `DefaultSightObjectRegistry.java`：增强以跟踪子对象映射
- **`CssSightMgr.java`**：维护子对象集合（`childSet` 等价结构）
- **`CSSSkillEffect_Buf.java`**（或等价类）：调用新方法
- **`CSSPassiveSkill.java`**（或等价类）：调用新方法
- **`CSSSkillEffect_Link.java`**（或等价类）：调用新方法
- **文档**：更新 `details/` 下视野系统分析文档，添加子对象调用链分析章节
