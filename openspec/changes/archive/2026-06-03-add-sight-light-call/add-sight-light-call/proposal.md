## Why

C++ 的 `CSSBattle::AddSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp)` 和 `RemoveSightLight` 函数在以下场景被调用：
1. **单位进入/离开战场时**（`SSBattle_Scene.cpp`）：当 `GetLightDistance() > 0` 时，将单位注册/注销为视野光源
2. **范围技能效果开始/结束时**（`SSSkillEffect_Range.cpp`）：当 `bIfHasEffect == true` 时，将范围效果注册/注销为视野光源

Java 侧已有底层实现：
- `ISSightLight` 接口已定义 ✅
- `CssSight.addSightLight()`/`removeSightLight()` 已存在 ✅
- `CssSightMgr.addSightLight()`/`removeSightLight()` 已存在 ✅

但**缺少对齐 C++ 调用点的高层入口方法**：
- `SightSystem` 中没有 `addSightLight`/`removeSightLight` 方法供游戏单位注册/注销光源
- 范围技能效果的 `AddSightLight`/`RemoveSightLight` 调用已部分实现，但缺少系统化的文档和测试

需要创建统一的 `addSightLight`/`removeSightLight` 入口，并补齐单元测试和文档。

## What Changes

- **新增 `SightSystem.addSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp)` 方法**：对齐 C++ `CSSBattle::AddSightLight`，按阵营获取/创建 `CssSight`，将光源添加到该 sight
- **新增 `SightSystem.removeSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp)` 方法**：对齐 C++ `CSSBattle::RemoveSightLight`，从阵营 sight 中移除光源
- **修改单位进入/离开战场逻辑**：当 `getLightDistance() > 0` 时调用 `addSightLight`/`removeSightLight`（对齐 C++ `SSBattle_Scene.cpp`）
- **验证范围技能效果调用点**：确认 `registerOrUpdateRangeModel`/`unregisterRangeModel` 已正确调用 `addSightLight`/`removeSightLight`
- **创建单元测试**：验证光源注册/注销的正确性和边界条件
- **更新文档**：在 `07.4.2-视野系统-AddSightObject函数分析与Java实现.md` 中新增 `AddSightLight/RemoveSightLight` 调用链分析章节

## Capabilities

### Modified Capabilities

- `sight-system`：新增 `addSightLight`/`removeSightLight` 统一入口，完善视野光源生命周期管理

## Impact

- **受影响的代码**：
  - `SightSystem.java`：新增 `addSightLight()`/`removeSightLight()` 方法
  - 单位进入/离开战场逻辑：调用新的 `addSightLight`/`removeSightLight`
  - `RangeSightObject.java` / 范围技能效果类：验证已有调用点
  - 单元测试文件：新增 `AddSightLightCallTest.java`
  - 文档：`07.4.2-视野系统-AddSightObject函数分析与Java实现.md`
- **受影响的 API**：新增 `SightSystem.addSightLight(ISSightLight, ISSightObject, GameObjectCamp)` 和 `removeSightLight(...)` 公有方法
- **对齐 C++**：
  - 核心函数：`CSSBattle::AddSightLight` (SSBattle.cpp:1013-1021)
  - 核心函数：`CSSBattle::RemoveSightLight` (SSBattle.cpp:1023-1031)
  - 底层函数：`CSSight::AddSightLight` (SSight.cpp:42-46)
  - 底层函数：`CSSight::RemoveSightLight` (SSight.cpp:48-52)
  - 调用点 1：`CSSBattle::EnterBattle` (SSBattle_Scene.cpp:64-68)
  - 调用点 2：`CSSBattle::LeaveBattle` (SSBattle_Scene.cpp:92-96)
  - 调用点 3：`CSSSkillEffect_Range::Begin` (SSSkillEffect_Range.cpp:98-101)
  - 调用点 4：`CSSSkillEffect_Range::End` (SSSkillEffect_Range.cpp:111-115)
