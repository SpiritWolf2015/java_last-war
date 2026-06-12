## 1. 实现removeSightByCamp方法

- [x] 1.1 在 `SightSystem.java` 中添加 `removeSightByCamp(GameObjectCamp camp)` 方法
- [x] 1.2 实现从 `campToSight` Map中查找指定阵营的视野
- [x] 1.3 实现从 `CssSightMgr` 中删除视野对象（调用 `cssSightMgr.removeSight(sight)`）
- [x] 1.4 实现从 `campToSight` Map中移除引用（调用 `campToSight.remove(campCode)`）
- [x] 1.5 添加 `null` 检查和提前返回（如果 `camp == null`，直接返回）

## 2. 添加单元测试

- [x] 2.1 添加测试方法：`testRemoveSightByCamp_WhenSightExists_shouldRemoveSight`
- [x] 2.2 添加测试方法：`testRemoveSightByCamp_WhenSightNotExists_shouldDoNothing`
- [x] 2.3 添加测试方法：`testRemoveSightByCamp_WhenCampIsNull_shouldDoNothing`

## 3. 更新文档

- [x] 3.1 更新 `details/11-视野系统-GetSightByCamp函数分析与Java实现.md`，添加 `removeSightByCamp` 的分析章节
