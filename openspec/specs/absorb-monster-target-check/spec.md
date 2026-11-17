# absorb-monster-target-check Specification

## Purpose

约束吸附野怪目标的判定口径：系统 SHALL 并列校验野怪标记与阵营敌对关系两层，对齐 C++ `IfWildNPC()` 与 `CFunction::IfEnemy` 的判定语义，避免仅凭敌对关系放行非野怪目标或仅凭野怪标记省略敌对校验。

## Requirements

### Requirement: 吸附野怪目标 SHALL 并列校验野怪标记与敌对关系
系统判定锁定目标是否为可吸附野怪时 SHALL 同时满足「野怪标记（对齐 C++ IfWildNPC() 的 Java 阵营近似）」与「目标与英雄单位的阵营敌对关系（对齐 C++ CFunction::IfEnemy）」两层，SHALL NOT 仅以敌对关系判定替代野怪标记，也 SHALL NOT 仅以野怪标记省略敌对关系判定。

#### Scenario: 野怪与英雄敌对时放行
- **WHEN** 锁定目标为野怪 NPC（ALL_ENEMY）且与英雄阵营敌对
- **THEN** 吸附条件 SHALL 放行

#### Scenario: 与英雄敌对但非野怪标记的 NPC 被拒绝
- **WHEN** 锁定目标与英雄阵营敌对，但不是野怪标记（如 CAMP_2 / CAMP_4 / CAMP_6 的敌方士兵）
- **THEN** 吸附条件 SHALL 拒绝，不得仅凭敌对关系放行

#### Scenario: 野怪类型与死亡等并列条件仍生效
- **WHEN** 目标不是 NPC、已死亡、属于祭坛兵，或野怪标记与敌对关系任一不满足
- **THEN** 吸附条件 SHALL 仍拒绝，各层并列生效

#### Scenario: 同奇偶 / 和平 / 两侧 ALL_ENEMY 不敌对时拒绝
- **WHEN** 目标与英雄阵营同奇偶、为 ALL_PEACE(0)，或两侧同为 ALL_ENEMY
- **THEN** 敌对关系判定 SHALL 为不敌对，吸附条件 SHALL 拒绝

#### Scenario: 现有配置行为不变
- **WHEN** 野怪为 ALL_ENEMY(-1) 且英雄为 CAMP_1 / CAMP_2（其余 1..6 同理）
- **THEN** 追加敌对校验前后判定结果 SHALL 一致
