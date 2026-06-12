## ADDED Requirements

### Requirement: Add child sight object

系统 SHALL 提供 `addChildSightObject(ISSightObject father, ISSightObject child)` 方法，将子视野对象添加到父视野对象。

当此方法被调用时，系统 SHALL 将 `child` 添加到 `father` 的子对象集合中。如果 `father` 在任意有观察者的 sight 中，系统 SHALL 对该 sight 的每个观察者调用 `child.onAppearInSight(watcherGuid, ctx)`。

#### Scenario: 父对象在有观察者的 sight 中时添加子对象

- **WHEN** `addChildSightObject(father, child)` 被调用
- **AND** `father` 在至少一个有观察者的 sight 中
- **THEN** 对 `father` 所在的有观察者的每个 sight，调用 `child.onAppearInSight(watcherGuid, ctx)`（其中 `watcherGuid` 是该 sight 的每个观察者）

#### Scenario: 父对象不在任何有观察者的 sight 中时添加子对象

- **WHEN** `addChildSightObject(father, child)` 被调用
- **AND** `father` 不在任何有观察者的 sight 中
- **THEN** 不调用 `child.onAppearInSight()`

#### Scenario: 父对象未注册到视野系统时添加子对象

- **WHEN** `addChildSightObject(father, child)` 被调用
- **AND** `father` 未注册到视野系统（不存在于 `CssSightMgr` 的跟踪结构中）
- **THEN** 方法直接返回，不执行任何操作

### Requirement: Remove child sight object

系统 SHALL 提供 `removeChildSightObject(ISSightObject father, ISSightObject child)` 方法，从父视野对象移除子视野对象。

当此方法被调用时，系统 SHALL 先对 `father` 所在的有观察者的每个 sight 调用 `child.onDisappearInSight(watcherGuid, ctx)`，再从 `father` 的子对象集合中移除 `child`。

#### Scenario: 父对象在有观察者的 sight 中时移除子对象

- **WHEN** `removeChildSightObject(father, child)` 被调用
- **AND** `father` 在至少一个有观察者的 sight 中
- **THEN** 对 `father` 所在的有观察者的每个 sight，调用 `child.onDisappearInSight(watcherGuid, ctx)`（其中 `watcherGuid` 是该 sight 的每个观察者）
- **AND** 从 `father` 的子对象集合中移除 `child`

#### Scenario: 父对象不在任何有观察者的 sight 中时移除子对象

- **WHEN** `removeChildSightObject(father, child)` 被调用
- **AND** `father` 不在任何有观察者的 sight 中
- **THEN** 从 `father` 的子对象集合中移除 `child`（不调用 `onDisappearInSight`）

### Requirement: Track child objects per parent

系统 SHALL 跟踪每个父对象有哪些子对象。

跟踪数据 SHALL 维护在 `CssSightMgr` 中，格式为 `Map<Long, Set<Long>> fatherToChildren`（父对象 GUID → 子对象 GUID 集合）。

#### Scenario: 添加子对象后跟踪数据正确

- **WHEN** `addChildSightObject(father, child)` 成功执行
- **THEN** `fatherToChildren.get(father.getSightGuid())` 包含 `child.getSightGuid()`

#### Scenario: 移除子对象后跟踪数据正确

- **WHEN** `removeChildSightObject(father, child)` 成功执行
- **THEN** `fatherToChildren.get(father.getSightGuid())` 不包含 `child.getSightGuid()`

### Requirement: Buff effect calls addChildSightObject on begin

当 Buff 效果开始时，系统 SHALL 将 Buff 作为目标单位的子视野对象添加。

#### Scenario: Buff 效果开始时调用 addChildSightObject

- **WHEN** Buff 效果开始（`Begin()` 方法被调用）
- **AND** Buff 尚未添加（`m_bIfBuffAdded == FALSE`）
- **THEN** 调用 `addChildSightObject(buff's target, buff)`

### Requirement: Buff effect calls removeChildSightObject on end

当 Buff 效果结束时，系统 SHALL 将 Buff 从目标单位的子视野对象中移除。

#### Scenario: Buff 效果结束时调用 removeChildSightObject

- **WHEN** Buff 效果结束（`End()` 方法被调用）
- **THEN** 调用 `removeChildSightObject(buff's target, buff)`

### Requirement: PassiveSkill calls addChildSightObject on add

当被动技能添加时，如果配置表明该被动技能有启动效果，系统 SHALL 将被动技能作为宿主单位的子视野对象添加。

#### Scenario: 被动技能添加时调用 addChildSightObject

- **WHEN** 被动技能被添加（`OnAdd()` 方法被调用）
- **AND** 配置表明该被动技能有启动效果（`m_pCfg->bIfHasStartEffect == true`）
- **AND** 宿主单位存在（`m_pcMasterGO != null`）
- **THEN** 调用 `addChildSightObject(passiveSkill's master, passiveSkill)`

### Requirement: PassiveSkill calls removeChildSightObject on remove

当被动技能移除时，如果配置表明该被动技能有启动效果，系统 SHALL 将被动技能从宿主单位的子视野对象中移除。

#### Scenario: 被动技能移除时调用 removeChildSightObject

- **WHEN** 被动技能被移除（`OnRemove()` 方法被调用）
- **AND** 配置表明该被动技能有启动效果（`m_pCfg->bIfHasStartEffect == true`）
- **AND** 宿主单位存在（`m_pcMasterGO != null`）
- **THEN** 调用 `removeChildSightObject(passiveSkill's master, passiveSkill)`

### Requirement: Link effect calls addChildSightObject on begin

当链接效果开始时，系统 SHALL 将链接效果作为目标单位的子视野对象添加。

#### Scenario: 链接效果开始时调用 addChildSightObject

- **WHEN** 链接效果开始（`Begin()` 方法被调用）
- **AND** 主单位存在（`m_pcMasterGO != NULL`）
- **THEN** 调用 `addChildSightObject(link's target, link)`

### Requirement: Link effect calls removeChildSightObject on end

当链接效果结束时，系统 SHALL 将链接效果从目标单位的子视野对象中移除。

#### Scenario: 链接效果结束时调用 removeChildSightObject

- **WHEN** 链接效果结束（`End()` 方法被调用）
- **AND** 主单位存在（`m_pcMasterGO != NULL`）
- **THEN** 调用 `removeChildSightObject(link's target, link)`
