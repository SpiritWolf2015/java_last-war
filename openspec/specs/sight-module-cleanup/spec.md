# sight-module-cleanup Specification

## Purpose

约定视野模块接口化重构收口后的稳定行为契约：用独立的视野对象类（`RangeSightObject`、`LinkSightObject`、`VirtualSightObject`、`BuffSightObject`、`PassiveSightObject`、`GameUnitSightAdapter`）彻底替代 `SightSystem` 内部的旧数据容器（`RangeSightModel` / `LinkSightModel` / `VirtualSightModel`），不保留新旧两套数据模型并存。

> 本规范定义了视野模块接口化重构完成后的稳定行为契约。
> 来源：openspec/changes/finish-sight-refactor/specs/sight-module-cleanup/spec.md（delta spec 同步）

---

## Requirements

### Requirement: 视野对象类结构

系统 SHALL 使用独立的视野对象类（`RangeSightObject`、`LinkSightObject`、`VirtualSightObject`、`BuffSightObject`、`PassiveSightObject`、`GameUnitSightAdapter`）替代 `SightSystem` 中的内部 Model 类（`RangeSightModel`、`LinkSightModel`、`VirtualSightModel`）。

#### Scenario: RangeSightObject 替代 RangeSightModel

- **WHEN** 系统需要处理 Range 类型视野对象
- **THEN** 使用 `RangeSightObject`（实现 `ISSightObject` 和 `ISSightLight`）替代已删除的 `SightSystem.RangeSightModel`

#### Scenario: LinkSightObject 替代 LinkSightModel

- **WHEN** 系统需要处理 Link 类型视野对象
- **THEN** 使用 `LinkSightObject`（实现 `ISSightObject`）替代已删除的 `SightSystem.LinkSightModel`

#### Scenario: VirtualSightObject 替代 VirtualSightModel

- **WHEN** 系统需要处理 Virtual/Trap/PrivateEffect/LevelObject 类型视野对象
- **THEN** 使用 `VirtualSightObject`（实现 `ISSightObject`）替代已删除的 `SightSystem.VirtualSightModel`

---

### Requirement: 视野对象注册中心

系统 SHALL 使用 `DefaultSightRegistryCenter`（实现 `SightObjectRegistry` 和 `SightLightRegistry`）统一管理所有视野对象的注册、查询和注销。

#### Scenario: 通过 Registry 获取视野对象

- **WHEN** `SightSystem` 或 `CssSightSourceAdapter` 需要访问某个视野对象
- **THEN** 通过 `SightObjectRegistry.getObject(guid)` 或 `SightLightRegistry.getLight(guid)` 获取对应的视野对象实例

#### Scenario: 多 Sight 容器约束（MAX_SIGHTS_PER_OBJECT = 3）

- **WHEN** 一个对象尝试注册第 4 个 sight 容器
- **THEN** `DefaultSightRegistryCenter.tryAcquireSightSlot()` 返回 `false`，该 sight 注册被拒绝

---

### Requirement: SightSystem 职责收敛

系统 SHALL 将 `SightSystem` 的职责收敛为：对象注册门面、light 注册门面、child 关系维护、watcher 生命周期处理、tick 驱动。

#### Scenario: SightSystem 不再包含内部 Model 类

- **WHEN** 查看 `SightSystem.java` 的源码
- **THEN** 不包含 `RangeSightModel`、`LinkSightModel`、`VirtualSightModel` 内部类的定义

#### Scenario: SightSystem 不再维护旧 Model Map

- **WHEN** 查看 `SightSystem.java` 的字段定义
- **THEN** 不包含 `rangeSightModels`、`linkSightModels`、`virtualSightModels` Map 字段

---

### Requirement: 视野对象可见性规则

系统 SHALL 通过 `ISSightObject` 接口方法（`isSightVisible`、`isInvisibleTo`、`isAlwaysVisibleTo`、`isInSightContainer`）定义各类视野对象的可见性规则。

#### Scenario: Trap 类型 owner-only 可见性

- **WHEN** 创建一个 owner-only 的 Trap 对象（`VirtualSightObject` 设置 `ownerOnlyVisible = true`）
- **THEN** 只有 owner 能够看到该 Trap，其他 watcher 看不到

#### Scenario: Trap 类型 camp 可见性

- **WHEN** 创建一个 camp-visible 的 Trap 对象（设置 `sightKey` 为 CAMP 类型）
- **THEN** 同 camp 的所有 watcher 都能看到该 Trap

#### Scenario: Private Effect owner-only 可见性

- **WHEN** 创建一个 Private Effect 对象
- **THEN** 只有 owner 能够看到该效果，其他 watcher 看不到

#### Scenario: Level Object 按 sightKey 分组可见

- **WHEN** 创建一个使用 SPECIAL sightKey 的 Level Object
- **THEN** 只有持有相同 sightKey 的 watcher 能够看到该对象

---

### Requirement: 单位运行态边界清理

系统 SHALL 在单位死亡或离线时，按正确顺序清理视野对象和 watcher 状态。

#### Scenario: 单位死亡时视野清理顺序

- **WHEN** 一个单位死亡
- **THEN** 先触发该单位的所有 child object（Buff/Passive）的 `onDisappearInSight`，再触发单位自身的 `onDisappearInSight`

#### Scenario: 单位离线时 watcher 清理

- **WHEN** 一个玩家离线
- **THEN** 该玩家的 watcher 被标记为 disconnected，不再接收新的 appear 消息，但已可见的对象不会立即 disappear（等待重连或超时）

---

### Requirement: SightNotifyService 统一发送

系统 SHALL 使用 `SightNotifyService` 统一承接所有视野对象的 appear/disappear 协议发送，避免 protobuf 逻辑散落到领域对象。

#### Scenario: 对象 appear 时通过 SightNotifyService 发送

- **WHEN** 一个 `ISSightObject` 的 `onAppearInSight(watcherGuid, ctx)` 被调用
- **THEN** 委托 `SightNotifyService` 发送对应协议的 GOAppear / RangeEffect / BuffEffect 等消息

#### Scenario: 对象 disappear 时通过 SightNotifyService 发送

- **WHEN** 一个 `ISSightObject` 的 `onDisappearInSight(watcherGuid, ctx)` 被调用
- **THEN** 委托 `SightNotifyService` 发送对应协议的 GODisappear 消息

---

### Requirement: 现有测试继续通过

系统 SHALL 确保所有现有测试在视野模块接口化重构后继续通过，不因结构性重构而改变外部行为。

#### Scenario: 运行完整测试套件

- **WHEN** 执行命令 `mvn test` 运行所有测试
- **THEN** 所有测试通过，无失败、无错误

#### Scenario: 视野相关测试覆盖

- **WHEN** 执行视野相关测试（`SightRangeEffectVisibilityTest`、`LinkSightCouplingTest`、`SightVirtualObjectNewWatcherTest`、`SightGameUnitAdapterTest`、`SightBuffSyncTest`、`PassiveSkillChildSightTest` 等）
- **THEN** 所有测试通过，验证 Range/Link/Virtual/Unit/Buff/Passive 对象的可见性、注册、注销、child 绑定等功能正常
