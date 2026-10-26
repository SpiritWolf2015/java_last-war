# battle-hero-assignment Specification

## Purpose

约定一场战斗内各座位英雄类型（`heroTypeId` / `GOAppear.AppearInfo.obj_type_id`）的确定规则：
真人自选优先，未指定的座位从机器人可选英雄池随机取，使同一局内多个英雄互不相同，便于联调时
在同一局里验收不同英雄的表现。该规则是联调增强——C++ 原件（`SSBattle.cpp:335-342`）在 AI 未指定时
同样回退成地图默认英雄，因此池不可用时 SHALL 保持原有 10001 兜底语义。

## Requirements

### Requirement: 一场战斗的 6 个英雄 SHALL 互不相同

战斗世界 bootstrap 时，6 个座位的 `heroTypeId` SHALL 互不相同（真人 + AI 队友 + AI 敌人），
以便联调时能在同一局里验收多个英雄。

英雄池 SHALL 取自 `UnitConfigManager.getRobotChooseHeroList()`
（C++ `GetRobotUseHeroVec` 的等价物，eOT 区间 10000~15000）。

#### Scenario: 6 个英雄两两不同
- **WHEN** 一场 6 人战斗进入 `IN_PROGRESS` 并 bootstrap 战斗世界
- **THEN** 6 条 `GOAppear.AppearInfo` 的 `obj_type_id` SHALL 两两不同
- **AND** 6 个 `Hero` 的 `heroTypeId` SHALL 两两不同

#### Scenario: 玩家自选的英雄 SHALL 被保留
- **WHEN** 真人玩家的 `BattleUserInfo.characterTypeId` 有效（> 0）
- **THEN** 该玩家的 `heroTypeId` SHALL 等于 `characterTypeId`
- **AND** SHALL NOT 被随机分配覆盖

#### Scenario: 随机但对同一场可复现
- **WHEN** 用同一场战斗的 seed 重复分配
- **THEN** 两次结果 SHALL 完全一致
- **AND** 不同 seed 的战斗 SHALL 尽量给出不同组合

#### Scenario: 池不足时降级而不是开不了局
- **WHEN** 英雄池为空（例如 `NotifyHeroCfgList` 尚未下发）
- **THEN** SHALL 回退成地图默认英雄（10001）并记录 warn
- **AND** SHALL NOT 抛异常、SHALL NOT 阻止战斗开始
- **WHEN** 英雄池不足 6 个
- **THEN** 先取完不重复的部分，剩余座位允许重复并 warn

### Requirement: 英雄差异化分配 SHALL 在 bootstrap 接入点生效

`BattleService#bootstrapBattleWorldIfNeeded` SHALL 在装配了 `BattleHeroTypeAssigner` 的前提下
把分配结果落到 `GOAppear.AppearInfo.obj_type_id`，使同一场战斗的 6 个英雄互不相同。
分配结果 SHALL NOT 只停留在分配器内部。

#### Scenario: 接入点已装配分配器时 6 个 obj_type_id 两两不同
- **WHEN** `BattleService` 装配了 `BattleHeroTypeAssigner` 且英雄池非空，一场 6 人战斗 bootstrap 战斗世界
- **THEN** 下发的 `GOAppear` SHALL 含 6 条 `AppearInfo`
- **AND** 6 条 `AppearInfo` 的 `obj_type_id` SHALL 两两不同
- **AND** 每个 `obj_type_id` SHALL 落在机器人可选英雄池区间（10000~15000）

#### Scenario: 分配器未装配时 SHALL 保持原有 10001 兜底
- **WHEN** `BattleService` 的 `heroTypeAssigner` 为 null（`@Autowired(required = false)` 未命中）
- **THEN** 所有座位未指定 `characterTypeId` 时 `obj_type_id` SHALL 全为 10001
- **AND** SHALL NOT 抛异常、SHALL NOT 阻止战斗开始

#### Scenario: session 缺失时 seed SHALL 取 battleId
- **WHEN** bootstrap 时 `EnhancedBattleSessionManager#getBattleSession` 返回 null
- **THEN** 传给 `BattleHeroTypeAssigner#assign` 的 seed SHALL 等于该场战斗的 `battleId`

#### Scenario: OB 位 SHALL NOT 占用分配座位
- **WHEN** 某个座位的 `BattleUserInfo.isObserver` 为 true
- **THEN** 该座位 SHALL NOT 出现在 `GOAppear` 的 `AppearInfo` 中
- **AND** SHALL NOT 消耗英雄池中的英雄（其余座位仍两两不同）

