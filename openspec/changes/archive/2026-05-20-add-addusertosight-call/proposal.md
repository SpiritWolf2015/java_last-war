## Why

Java 移植需要对齐 C++ `CSSBattle::AddISSUserToSight` 函数的所有调用点逻辑。当前 Java `SightSystem` 已实现 `addUserToSight` 方法，但缺少在正确时机调用该方法 logic。C++ 代码中有 3 个调用点：
1. 战场开始时，玩家进入战斗（SSBattle.cpp:433）
2. 玩家断线重连后重新进入战场（SSBattle.cpp:902）
3. OB 观众通过 OB 系统加入战场（SSBattle_Func.cpp:213）

本 change 旨在添加这些调用点，确保 Java 代码与 C++ 行为对齐。

## What Changes

- 在玩家进入战场时调用 `addUserToSight`（对齐 C++ 调用点 1）
- 在玩家重连时调用 `addUserToSight`（对齐 C++ 调用点 2）
- 在 OB 观众进入战场时调用 `addUserToSight`（对齐 C++ 调用点 3）
- 添加单元测试验证调用点逻辑的正确性
- 更新文档记录调用点实现细节

## Capabilities

### New Capabilities

<!-- 无新增能力 -->

### Modified Capabilities

- `add-user-to-sight`: 添加调用点，在玩家进入战场、重连、OB 观众进入时调用 `addUserToSight` 方法

## Impact

- **代码**: `scene-server/src/main/java/.../battle/system/SightSystem.java`、玩家进入战场相关代码、重连相关代码、OB 观众相关代码
- **API**: 修改现有逻辑，添加 `addUserToSight` 调用
- **依赖**: 依赖已实现 `addUserToSight(long playerGuid, GameObjectCamp camp, boolean ifOBSight)` 方法
- **测试**: 新增测试用例验证调用点逻辑
- **文档**: 更新 `details/07.4.1-视野系统-GetSightByCamp函数分析与Java实现.md`，添加调用点分析章节
