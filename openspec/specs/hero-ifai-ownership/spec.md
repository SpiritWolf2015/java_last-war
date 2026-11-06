# hero-ifai-ownership Specification

## Purpose

约定英雄「是否由 AI 驱动」属性的归属：SHALL 作为英雄自身属性存在（对齐 C++ `CSSHero::IfAI()`），SHALL NOT 由 battle 级 service 按玩家 guid 复制一份。

## Requirements

### Requirement: 「是否由 AI 驱动」SHALL 由英雄自身表达，SHALL NOT 由 battle 级 service 按玩家 guid 复制一份

「是否由 AI 驱动」SHALL 作为英雄自身的属性存在（对齐 C++ `CSSHero::IfAI()`）；
battle 级 service SHALL NOT 再以玩家 guid 为 key 维护该属性的索引表。
玩家级真值 SHALL 取自战斗的用户信息（`BattleUserInfo.isAI`），SHALL NOT 复制进 battle 级 service。

#### Scenario: 英雄已存在时判定是否 AI 驱动

- **WHEN** 需要判定某个英雄是否由 AI 驱动
- **THEN** SHALL 依据该英雄自身的 AI 组件类型判定
- **AND** SHALL NOT 用玩家 guid 去 battle 级索引反查

#### Scenario: 英雄尚未创建时判定是否 AI 驱动

- **WHEN** 玩家已被标记为 AI，但其英雄单位尚未创建
- **THEN** SHALL 回退到战斗用户信息的 `isAI` 字段判定
- **AND** 该英雄创建后 SHALL 被升级为由 AI 驱动，无需调用方再次标记

#### Scenario: 取消 AI 驱动

- **WHEN** 取消某个英雄的 AI 驱动标记
- **THEN** 该英雄 SHALL 停止行为树驱动
- **AND** 该英雄的机器人专属状态（行为树、按路径移动运行态）SHALL 随之丢弃
