## Why

C++ 的 `CSSBattle::AddSightObject(ISSightObject* pSO)` 函数在多个场景被调用：
1. **单位进入战场时**（`EnterBattle`）：将游戏单位（英雄/NPC）注册为可见对象
2. **范围技能效果开始时**（`CSSSkillEffect_Range::Begin`）：将范围效果注册为可见对象

Java 侧已有 `ISSightObject` 接口和 `SightSystem` 中的相关注册逻辑，但**缺少 `addSightObject` / `removeSightObject` 的统一入口方法**，导致：
- 游戏单位进入/离开战场时，视野对象注册/注销逻辑分散在各处
- 范围技能、Link、Buff 等 `ISSightObject` 实现类无法统一注册到视野系统
- 与 C++ `CSSightMgr::AddSightObject` / `RemoveSightObject` 行为不对齐

需要移植 C++ 的 `AddSightObject` / `RemoveSightObject` 调用链到 Java，建立统一的视野对象注册/注销入口。

## What Changes

- **新增 `SightSystem.addSightObject(ISSightObject obj)` 方法**：对齐 C++ `CSSightMgr::AddSightObject`，将对象注册到视野系统，并立即向可见观察者发送 Appear 消息
- **新增 `SightSystem.removeSightObject(ISSightObject obj)` 方法**：对齐 C++ `CSSightMgr::RemoveSightObject`，将对象从视野系统注销，并立即向观察者发送 Disappear 消息
- **修改 `SightRegistryCenter`**：提供 `ISSightObject` 的注册/注销能力
- **修改单位进入/离开战场逻辑**：调用 `addSightObject` / `removeSightObject`（对齐 C++ `EnterBattle` / `LeaveBattle`）
- **修改 `RangeSightObject` 生命周期**：在范围效果开始/结束时调用 `addSightObject` / `removeSightObject`（对齐 C++ `CSSSkillEffect_Range::Begin/End`）

## Capabilities

### Modified Capabilities

- `sight-system`：新增 `addSightObject` / `removeSightObject` 统一入口，完善视野对象生命周期管理

## Impact

- **受影响的代码**：
  - `SightSystem.java`：新增 `addSightObject()` / `removeSightObject()` 方法
  - `SightRegistryCenter.java` / `DefaultSightRegistryCenter.java`：提供 `ISSightObject` 注册/注销支持
  - 单位进入/离开战场逻辑：调用新的 `addSightObject` / `removeSightObject`
  - `RangeSightObject.java` / 相关技能效果类：在生命周期方法中调用注册/注销
- **受影响的 API**：新增 `SightSystem.addSightObject(ISSightObject)` 和 `removeSightObject(ISSightObject)` 公有方法
- **对齐 C++**：
  - 核心函数：`CSSightMgr::AddSightObject` (SSightMgr.cpp:75-92)
  - 核心函数：`CSSightMgr::RemoveSightObject` (SSightMgr.cpp:116-135)
  - 调用点 1：`CSSBattle::EnterBattle` (SSBattle_Scene.cpp:70)
  - 调用点 2：`CSSBattle::LeaveBattle` (SSBattle_Scene.cpp:92-98)
  - 调用点 3：`CSSSkillEffect_Range::Begin` (SSSkillEffect_Range.cpp:98-101)
  - 调用点 4：`CSSSkillEffect_Range::End` (SSSkillEffect_Range.cpp:109-115)
