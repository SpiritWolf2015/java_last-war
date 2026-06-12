## Why

Java移植需要对齐C++ `CSSBattle::RemoveSightByCamp(EGameObjectCamp eCamp)` 函数，以便在玩家离开战场或战斗结束时清理不需要的阵营视野，防止内存泄漏。当前Java `SightSystem` 已实现了 `getSightByCamp`（对应C++ `GetSightByCamp`），但缺少配对的移除方法。

## What Changes

- 添加新Java方法 `removeSightByCamp(GameObjectCamp camp)` 到 `SightSystem`
- 对齐C++ `CSSBattle::RemoveSightByCamp(EGameObjectCamp eCamp)` 的逻辑
- 在战斗结束时清理阵营视野，释放资源
- 添加单元测试验证移除逻辑的正确性

## Capabilities

### New Capabilities

- `remove-sight-by-camp`: 移除指定阵营的视野，包括从 `CssSightMgr` 中删除视野对象并从 `campToSight` Map中移除引用

### Modified Capabilities

<!-- 无现有能力的需求变更 -->

## Impact

- **代码**: `scene-server/src/main/java/.../battle/system/SightSystem.java`
- **API**: 新增 `removeSightByCamp(GameObjectCamp camp)` 公共方法
- **依赖**: 依赖现有 `CssSightMgr.removeSight(CssSight sight)` 方法
- **测试**: 新增 `SightSystemTest` 测试用例
- **文档**: 更新 `details/11-视野系统-GetSightByCamp函数分析与Java实现.md`，添加 `removeSightByCamp` 的分析
