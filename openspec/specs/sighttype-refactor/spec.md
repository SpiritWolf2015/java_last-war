# sighttype-refactor Specification

## Purpose

把 Java `SightType` 枚举收敛为与 C++ `ESightType` 对齐的 2 个值（DEFAULT / OB，表示视野机制），并把视野分组概念拆到新增的 `SightGroup` 枚举（DEFAULT / CAMP / SPECIAL），对齐 C++ 用多个 `CSSight` 实例表达分组的设计。

## Requirements


### Requirement: SightType 枚举与 C++ ESightType 对齐

`SightType` 枚举 SHALL 仅包含与 C++ `ESightType` 对齐的 2 个值：

- `DEFAULT`：对应 `ESightType_Normal`，使用光源进行视野判定
- `OB`：对应 `ESightType_OB`，全图可见

`SightType` SHALL NOT 包含 `CAMP` 或 `SPECIAL` 等值。

#### Scenario: SightType 只有 2 个值

- **WHEN** 查看 `SightType.java`
- **THEN** 系统 SHALL 只定义 `DEFAULT` 和 `OB` 两个枚举值

---

### Requirement: 新增 SightGroup 枚举描述视野分组

系统 SHALL 新增 `SightGroup` 枚举，用于描述"对象属于哪个 Sight 实例"（对应 C++ 多个 `CSSight` 实例的设计）：

- `DEFAULT`：默认分组
- `CAMP`：阵营分组
- `SPECIAL`：专用分组（用于关卡脚本/阶段隔离等）

#### Scenario: SightGroup 有 3 个值

- **WHEN** 查看 `SightGroup.java`
- **THEN** 系统 SHALL 定义 `DEFAULT`、`CAMP`、`SPECIAL` 三个枚举值

---

### Requirement: SightKey 使用 SightGroup 作为分组字段

`SightKey` 类 SHALL 使用 `SightGroup` 类型的字段（命名 `groupType`）替代原有的 `SightType` 类型字段（命名 `type`）。

`SightKey` 的构造方法 SHALL 接受 `SightGroup` 作为第一个参数。

#### Scenario: SightKey 构造使用 SightGroup

- **WHEN** 调用 `new SightKey(SightGroup.CAMP, campId)`
- **THEN** 系统 SHALL 创建 `SightKey` 实例，其 `groupType` 为 `SightGroup.CAMP`，`group` 为 `campId`

#### Scenario: SightKey 的 equals/hashCode 使用 groupType

- **WHEN** 两个 `SightKey` 的 `groupType` 和 `group` 都相同
- **THEN** `equals()` SHALL 返回 `true`，`hashCode()` SHALL 返回相同值

---

### Requirement: VirtualSightObject 和 RangeSightObject 返回 SightGroup

`VirtualSightObject.getSightType()` SHALL 重命名为 `getSightGroup()`，返回类型从 `SightType` 改为 `SightGroup`。

`RangeSightObject.getSightType()` SHALL 同样重命名为 `getSightGroup()`，返回类型从 `SightType` 改为 `SightGroup`。

#### Scenario: VirtualSightObject 返回 CAMP 分组

- **WHEN** `VirtualSightObject` 的构造参数 `isCampSight` 为 `true`
- **THEN** `getSightGroup()` SHALL 返回 `SightGroup.CAMP`

#### Scenario: RangeSightObject 返回 SPECIAL 分组

- **WHEN** `RangeSightObject` 用于关卡脚本阶段隔离
- **THEN** `getSightGroup()` SHALL 返回 `SightGroup.SPECIAL`

---

### Requirement: SightSystem 中 SightKey 构造点更新

`SightSystem.java` 中所有 `SightKey` 构造点 SHALL 使用 `SightGroup` 替代 `SightType`。

#### Scenario: CAMP 分组 SightKey 构造

- **WHEN** 为阵营视野创建 `SightKey`
- **THEN** 系统 SHALL 使用 `new SightKey(SightGroup.CAMP, campId)`

#### Scenario: SPECIAL 分组 SightKey 构造

- **WHEN** 为专用视野创建 `SightKey`
- **THEN** 系统 SHALL 使用 `new SightKey(SightGroup.SPECIAL, stageId)`

#### Scenario: DEFAULT 分组 SightKey 构造

- **WHEN** 为默认视野创建 `SightKey`
- **THEN** 系统 SHALL 使用 `new SightKey(SightGroup.DEFAULT, 0)`

---

### Requirement: 视野判定逻辑保持不变

`CssSightMgr.Sight.isInSight()` 中的视野判定逻辑 SHALL 不受影响。`SightType.OB` 分支 SHALL 继续使用 `SightType` 枚举（而非 `SightGroup`）。

#### Scenario: OB 类型视野全图可见

- **WHEN** `sight.sightType == SightType.OB`
- **THEN** `isInSight()` SHALL 返回 `true`（无需遍历光源）

#### Scenario: DEFAULT 类型视野使用光源判定

- **WHEN** `sight.sightType == SightType.DEFAULT`
- **THEN** `isInSight()` SHALL 遍历 `lightSet` 中的光源进行判定
