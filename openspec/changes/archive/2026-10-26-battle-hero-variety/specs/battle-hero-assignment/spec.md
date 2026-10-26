## ADDED Requirements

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
