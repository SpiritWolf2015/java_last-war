## ADDED Requirements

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
