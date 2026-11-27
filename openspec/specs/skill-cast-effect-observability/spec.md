# skill-cast-effect-observability Specification

## Purpose

定义技能施放效果的可观测性契约：施放时 SHALL 记录创建的效果清单；表现类效果未出现时 SHALL 能从日志判断是配置解析缺失还是通知未下发，便于联调定位。

## Requirements

### Requirement: 技能施放 SHALL 记录效果与通知的可观测日志

每次技能或普攻开始施放并创建效果时，系统 SHALL 记录一条可观测日志，
内容 SHALL 包含战斗 ID、施放者、技能 ID、是否普攻、效果 ID 列表与各自的效果类型、目标 objGuid，
使得「客户端没有特效」可以被定位到是效果未创建、通知未下发还是客户端未解析。

#### Scenario: 施放时 SHALL 记录创建的效果清单

- **WHEN** 任意单位施放技能或普攻，并创建了效果
- **THEN** 系统 SHALL 记录一条含效果 ID 与效果类型的日志，SHALL NOT 只记录服务器端的伤害效果

#### Scenario: 表现类效果未出现时 SHALL 能从日志判断原因

- **WHEN** 客户端看不到某次施放的特效
- **THEN** 运维 SHALL 能凭该次施放的日志判断表现类效果（Emit / Range / Leading）是否已被创建
