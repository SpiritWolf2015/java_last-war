## ADDED Requirements

### Requirement: 删除 RangeSightModel 内部类

系统 SHALL 从 `SightSystem.java` 中删除 `RangeSightModel` 内部类，并将其所有运行时数据字段迁移到 `RangeSightObject` 类中。

#### Scenario: 删除 RangeSightModel 后编译通过

- **WHEN** 删除了 `SightSystem.RangeSightModel` 类
- **THEN** 所有引用 `RangeSightModel` 的代码都已修改为使用 `RangeSightObject`，项目编译通过

#### Scenario: RangeSightObject 包含原 Model 的所有字段

- **WHEN** 查看 `RangeSightObject` 类的定义
- **THEN** 包含原 `RangeSightModel` 中的所有运行时数据字段（如位置、可见性、light 半径等）

### Requirement: 删除 LinkSightModel 内部类

系统 SHALL 从 `SightSystem.java` 中删除 `LinkSightModel` 内部类，并将其所有运行时数据字段迁移到 `LinkSightObject` 类中。

#### Scenario: 删除 LinkSightModel 后编译通过

- **WHEN** 删除了 `SightSystem.LinkSightModel` 类
- **THEN** 所有引用 `LinkSightModel` 的代码都已修改为使用 `LinkSightObject`，项目编译通过

#### Scenario: LinkSightObject 包含原 Model 的所有字段

- **WHEN** 查看 `LinkSightObject` 类的定义
- **THEN** 包含原 `LinkSightModel` 中的所有运行时数据字段（如目标 GUID、起始位置等）

### Requirement: 删除 VirtualSightModel 内部类

系统 SHALL 从 `SightSystem.java` 中删除 `VirtualSightModel` 内部类，并将其所有运行时数据字段迁移到 `VirtualSightObject` 类中。

#### Scenario: 删除 VirtualSightModel 后编译通过

- **WHEN** 删除了 `SightSystem.VirtualSightModel` 类
- **THEN** 所有引用 `VirtualSightModel` 的代码都已修改为使用 `VirtualSightObject`，项目编译通过

#### Scenario: VirtualSightObject 包含原 Model 的所有字段

- **WHEN** 查看 `VirtualSightObject` 类的定义
- **THEN** 包含原 `VirtualSightModel` 中的所有运行时数据字段（如 owner GUID、sightKey、可见性规则等）

### Requirement: 清理 SightSystem 中的旧 Map

系统 SHALL 从 `SightSystem` 中删除维护旧 Model 实例的 Map（`rangeSightModels`、`linkSightModels`、`virtualSightModels`），改为从 `SightObjectRegistry` 获取对象实例。

#### Scenario: 删除旧 Map 后编译通过

- **WHEN** 删除了 `SightSystem` 中的 `rangeSightModels`、`linkSightModels`、`virtualSightModels` Map 字段
- **THEN** 所有通过 Map 访问 Model 实例的代码都已修改为从 `SightObjectRegistry` 获取，项目编译通过

#### Scenario: 通过 Registry 获取对象实例

- **WHEN** `SightSystem` 需要访问某个 Range/Link/Virtual 对象
- **THEN** 通过 `SightObjectRegistry.getObject(guid)` 获取对应的 `RangeSightObject`/`LinkSightObject`/`VirtualSightObject` 实例

### Requirement: 现有测试继续通过

系统 SHALL 确保所有现有测试在删除旧 Model 类后继续通过，不因结构性重构而改变外部行为。

#### Scenario: 运行现有测试套件

- **WHEN** 执行命令 `mvn test` 运行所有测试
- **THEN** 所有测试通过，无失败、无错误

#### Scenario: 视野相关测试覆盖

- **WHEN** 执行视野相关测试（`SightRangeEffectVisibilityTest`、`LinkSightCouplingTest`、`SightVirtualObjectNewWatcherTest` 等）
- **THEN** 所有测试通过，验证 Range/Link/Virtual 对象的可见性、注册、注销、child 绑定等功能正常

### Requirement: 补充 Trap 类型可见性测试

系统 SHALL 添加针对 Trap 类型（`VirtualSightObject` 的一种）的可见性规则测试。

#### Scenario: Trap 的 owner-only 可见性

- **WHEN** 创建一个 owner-only 的 Trap 对象
- **THEN** 只有 owner 能够看到该 Trap，其他 watcher 看不到

#### Scenario: Trap 的 camp 可见性

- **WHEN** 创建一个 camp-visible 的 Trap 对象
- **THEN** 同 camp 的所有 watcher 都能看到该 Trap

### Requirement: 补充 Private Effect 可见性测试

系统 SHALL 添加针对 Private Effect 类型（`VirtualSightObject` 的一种）的 owner-only 可见性测试。

#### Scenario: Private Effect 仅对 owner 可见

- **WHEN** 创建一个 Private Effect 对象
- **THEN** 只有 owner 能够看到该效果，其他 watcher 看不到

### Requirement: 补充 Level Object 的 SPECIAL sightKey 测试

系统 SHALL 添加针对 Level Object 类型（`VirtualSightObject` 的一种）的 SPECIAL sightKey 分组可见性测试。

#### Scenario: Level Object 按 sightKey 分组可见

- **WHEN** 创建一个使用 SPECIAL sightKey 的 Level Object
- **THEN** 只有持有相同 sightKey 的 watcher 能够看到该对象

### Requirement: 补充运行态边界测试

系统 SHALL 添加针对单位运行态边界的测试，验证在单位死亡/离线时视野清理顺序的正确性。

#### Scenario: 单位死亡时视野清理顺序

- **WHEN** 一个单位死亡
- **THEN** 先触发该单位的所有 child object（Buff/Passive）的 `onDisappearInSight`，再触发单位自身的 `onDisappearInSight`

#### Scenario: 单位离线时 watcher 清理

- **WHEN** 一个玩家离线
- **THEN** 该玩家的 watcher 被标记为 disconnected，不再接收新的 appear 消息，但已可见的对象不会立即 disappear（等待重连或超时）

### Requirement: SightSystem 变薄

系统 SHALL 在删除旧 Model 类后，显著减少 `SightSystem` 的代码量和职责。

#### Scenario: SightSystem 不再包含内部 Model 类

- **WHEN** 查看 `SightSystem.java` 的源码
- **THEN** 不包含 `RangeSightModel`、`LinkSightModel`、`VirtualSightModel` 内部类的定义

#### Scenario: SightSystem 主要职责为装配和生命周期驱动

- **WHEN** 查看 `SightSystem.java` 的方法列表
- **THEN** 主要方法为：` onUnitRegistered`、`onUnitRemoved`、`registerOrUpdateRangeModel`、`unregisterRangeModel` 等装配方法，以及 `tick` 驱动方法
