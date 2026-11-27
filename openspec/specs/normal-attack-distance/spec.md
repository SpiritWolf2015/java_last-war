# normal-attack-distance Specification

## Purpose

定义普攻距离判定的契约：普攻 SHALL 以单位战斗属性 AttackDist 作为够得着/够不着的判据，未配置时 SHALL 回退到技能配置距离；非普攻技能 SHALL 仍按技能配置距离判定。

## Requirements

### Requirement: 普攻的距离判定 SHALL 使用单位战斗属性 AttackDist

普攻（NORMAL_ATTACK）是否能打到目标，SHALL 按该单位的攻击距离属性判定，
该属性 SHALL 取自单位配置的战斗属性 n32AttackDist；SHALL NOT 单用技能配置里的释放距离。
非普攻技能仍 SHALL 按技能配置的释放距离判定。
单位未配置 AttackDist（值为 0）时，允许回退到技能配置的释放距离。

#### Scenario: 普攻超出单位攻击距离时 SHALL 判为够不着

- **WHEN** 英雄对某个敌方单位发起普攻，双方距离大于该英雄的 AttackDist
- **THEN** 本次普攻 SHALL 被判为超出距离（进入追击），SHALL NOT 直接命中

#### Scenario: 普攻在单位攻击距离内时 SHALL 判为够得着

- **WHEN** 英雄对某个敌方单位发起普攻，双方距离小于等于该英雄的 AttackDist
- **THEN** 本次普攻 SHALL 被判为在距离内，可以立即施放

#### Scenario: 非普攻技能仍按技能配置距离判定

- **WHEN** 英雄施放一个非普攻技能
- **THEN** 距离判定 SHALL 使用该技能配置里的释放距离，SHALL NOT 被单位 AttackDist 覆盖

#### Scenario: 未配置 AttackDist 时 SHALL 回退到技能配置距离

- **WHEN** 单位的 AttackDist 为 0（配置缺失），发起普攻
- **THEN** 距离判定 SHALL 回退到技能配置的释放距离，SHALL NOT 把普攻距离判成 0
