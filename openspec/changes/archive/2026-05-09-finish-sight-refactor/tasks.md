## 1. 准备工作

- [x] 1.1 运行所有现有视野相关测试，记录基线通过率
- [x] 1.2 详细分析 `SightSystem.RangeSightModel` 的所有字段和使用场景
- [x] 1.3 详细分析 `SightSystem.LinkSightModel` 的所有字段和使用场景
- [x] 1.4 详细分析 `SightSystem.VirtualSightModel` 的所有字段和使用场景

## 2. 迁移 RangeSightModel → RangeSightObject

- [x] 2.1 将 `RangeSightModel` 中的所有字段移动到 `RangeSightObject` 类中
- [x] 2.2 修改 `SightSystem.registerOrUpdateRangeModelInternal(...)` 方法，改为直接使用 `RangeSightObject`
- [x] 2.3 修改 `SightSystem.unregisterRangeModelInternal(...)` 方法，改为直接使用 `RangeSightObject`
- [x] 2.4 删除 `SightSystem` 中的 `rangeSightModels` Map 字段
- [x] 2.5 修改所有引用 `rangeSightModels` Map 的代码，改为从 `SightObjectRegistry` 获取
- [x] 2.6 删除 `RangeSightModel` 内部类定义
- [x] 2.7 编译项目，修复所有编译错误
- [x] 2.8 运行测试，确保 `SightRangeEffectVisibilityTest` 等测试通过

## 3. 迁移 LinkSightModel → LinkSightObject

- [x] 3.1 将 `LinkSightModel` 中的所有字段移动到 `LinkSightObject` 类中
- [x] 3.2 修改 `SightSystem.registerOrUpdateLinkModel(...)` 方法，改为直接使用 `LinkSightObject`
- [x] 3.3 修改 `SightSystem.unregisterLinkModel(...)` 方法，改为直接使用 `LinkSightObject`
- [x] 3.4 删除 `SightSystem` 中的 `linkSightModels` Map 字段
- [x] 3.5 修改所有引用 `linkSightModels` Map 的代码，改为从 `SightObjectRegistry` 获取
- [x] 3.6 删除 `LinkSightModel` 内部类定义
- [x] 3.7 编译项目，修复所有编译错误
- [x] 3.8 运行测试，确保 `LinkSightCouplingTest` 等测试通过

## 4. 迁移 VirtualSightModel → VirtualSightObject

- [x] 4.1 将 `VirtualSightModel` 中的所有字段移动到 `VirtualSightObject` 类中
- [x] 4.2 修改 `SightSystem.registerOrUpdateVirtualModel(...)` 方法，改为直接使用 `VirtualSightObject`
- [x] 4.3 修改 `SightSystem.unregisterVirtualModel(...)` 方法，改为直接使用 `VirtualSightObject`
- [x] 4.4 删除 `SightSystem` 中的 `virtualSightModels` Map 字段
- [x] 4.5 修改所有引用 `virtualSightModels` Map 的代码，改为从 `SightObjectRegistry` 获取
- [x] 4.6 删除 `VirtualSightModel` 内部类定义
- [x] 4.7 编译项目，修复所有编译错误
- [x] 4.8 运行测试，确保 `SightVirtualObjectNewWatcherTest` 等测试通过

## 5. 清理 SightSystem

- [x] 5.1 简化 `SightSystem` 的注册/注销方法，移除对已删除 Map 的引用
- [x] 5.2 检查 `SightSystem` 中是否还有对旧 Model 类的任何引用，如有则修改
- [x] 5.3 运行完整的测试套件，确保所有测试通过

## 6. 补充 Trap 类型可见性测试

- [x] 6.1 在 `SightVirtualObjectNewWatcherTest` 中添加测试用例：`testTrapOwnerOnlyVisibility`
- [x] 6.2 在 `SightVirtualObjectNewWatcherTest` 中添加测试用例：`testTrapCampVisibility`

## 7. 补充 Private Effect 可见性测试

- [x] 7.1 在 `SightVirtualObjectNewWatcherTest` 中添加测试用例：`testPrivateEffectOwnerOnlyVisibility`

## 8. 补充 Level Object 的 SPECIAL sightKey 测试

- [x] 8.1 在 `SightSpecialKeyScopedVisibilityTest` 中添加测试用例：`testLevelObjectSpecialSightKeyVisibility`

## 9. 补充运行态边界测试

- [x] 9.1 在 `SightGameUnitAdapterTest` 中添加测试用例：`testUnitDeathCleanupOrder`
- [x] 9.2 在 `SightDisconnectWatcherCleanupTest` 中添加测试用例：`testWatcherCleanupOnOffline`

## 10. 验证与文档更新

- [x] 10.1 运行完整的测试套件，确保所有测试通过（目标：0 失败、0 错误）
- [x] 10.2 更新 `08-Java迁移代码对照表.md`，将视野模块的"对齐程度"从"部分对齐"修改为"基本对齐"
- [x] 10.3 更新 `details/07-视野系统-Java接口化重构最小类图与包结构清单.md`，反映最终的代码结构
- [x] 10.4 创建 `details/07-视野系统-接口化重构收尾完成记录.md`，记录本次清理的详细内容
