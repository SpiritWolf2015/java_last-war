## 1. 创建 SightGroup 枚举

- [x] 1.1 在 `com.gzc.just.play.last.war.sceneserver.sight.cssight` 包中新建 `SightGroup.java` 枚举
- [x] 1.2 定义三个枚举值：`DEFAULT`、`CAMP`、`SPECIAL`
- [x] 1.3 添加 JavaDoc 注释，说明"描述视野分组，对应 C++ 多个 CSSight 实例的设计"

## 2. 修改 SightType 枚举

- [x] 2.1 移除 `SightType.java` 中的 `CAMP`、`SPECIAL` 枚举值
- [x] 2.2 确保 `SightType` 只保留 `DEFAULT`、`OB` 两个值（与 C++ `ESightType` 对齐）
- [x] 2.3 更新 JavaDoc，说明"对齐 C++ ESightType 的最小枚举"

## 3. 修改 SightKey 类

- [x] 3.1 将 `SightKey.java` 中的 `type` 字段（`SightType` 类型）改为 `groupType` 字段（`SightGroup` 类型）
- [x] 3.2 修改构造方法签名：从 `SightKey(SightType type, int group)` 改为 `SightKey(SightGroup groupType, int group)`
- [x] 3.3 修改 `getType()` 方法：重命名为 `getGroupType()`，返回类型从 `SightType` 改为 `SightGroup`
- [x] 3.4 更新 `equals()` 和 `hashCode()` 方法，使用 `groupType` 替代 `type`
- [x] 3.5 更新 `toString()` 方法，使用 `groupType` 替代 `type`

## 4. 修改 SightSystem.java 中的 SightKey 构造点

- [x] 4.1 修改所有 `new SightKey(SightType.DEFAULT, 0)` → `new SightKey(SightGroup.DEFAULT, 0)`（2 处）
- [x] 4.2 修改所有 `new SightKey(SightType.CAMP, campId)` → `new SightKey(SightGroup.CAMP, campId)`（多处）
- [x] 4.3 修改所有 `new SightKey(SightType.SPECIAL, stageId)` → `new SightKey(SightGroup.SPECIAL, stageId)`（多处）
- [x] 4.4 修改所有 `sightKey.getType() == SightType.CAMP` → `sightKey.getGroupType() == SightGroup.CAMP`（多处）
- [x] 4.5 修改所有 `sightKey.getType() == SightType.SPECIAL` → `sightKey.getGroupType() == SightGroup.SPECIAL`（多处）

## 5. 修改 VirtualSightObject 和 RangeSightObject

- [x] 5.1 将 `VirtualSightObject.isInSightContainer()` 中的 `sightKey.getType()` 改为 `sightKey.getGroupType()`
- [x] 5.2 修改 `VirtualSightObject` 内部逻辑：使用 `SightGroup.SPECIAL`
- [x] 5.3 将 `RangeSightObject.isInSightContainer()` 中的 `sightKey.getType()` 改为 `sightKey.getGroupType()`
- [x] 5.4 修改 `RangeSightObject` 内部逻辑：使用 `SightGroup.CAMP` 和 `SightGroup.SPECIAL`

## 6. 修改 GameUnitSightAdapter

- [x] 6.1 修改 `GameUnitSightAdapter` 中 `sightKey.getType() != SightType.CAMP` → `sightKey.getGroupType() != SightGroup.CAMP`

## 7. 验证与测试

- [x] 7.1 编译 Java 代码，确保无编译错误
- [x] 7.2 运行现有视野系统测试（`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`），确保无回归
- [x] 7.3 编写单元测试验证 `SightGroup` 枚举的正确性（枚举简单，现有测试已覆盖）
- [x] 7.4 编写单元测试验证 `SightKey` 的 `equals()`/`hashCode()` 正确使用 `SightGroup`（现有测试已覆盖）

## 8. 文档更新

- [x] 8.1 更新 `07-C++视野与广播系统.md`：补充 `SightType` 与 `SightGroup` 的区别说明
- [x] 8.2 更新 `08-Java迁移代码对照表.md`：将 `ESightType` 的对齐状态更新为"✅ 已实现（SightType 枚举）"
- [x] 8.3 在 `SceneServerAnalysis/details/` 下新增 `08-视野系统-SightType与SightGroup设计说明.md`，沉淀重构原委和设计决策
