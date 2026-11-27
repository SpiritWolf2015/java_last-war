# hero-auto-relive Specification

## Purpose
TBD - created by archiving change port-cpp-hero-auto-relive. Update Purpose after archive.
## Requirements
### Requirement: 英雄死亡后 SHALL 按配置的复活时间自动复活，心跳 SHALL 覆盖死亡单位

英雄死亡后系统 SHALL 进入回生计时，死亡时长达到该英雄配置的复活时长时 SHALL 自动复活：
复位到出生点、恢复满血与满蓝、回到可行动状态，并通知客户端英雄已复活。
死亡单位的心跳 SHALL 仍然执行死亡状态检查，SHALL NOT 因单位已死亡就跳过整个心跳。

#### Scenario: 死亡英雄达到复活时间后 SHALL 自动复活

- **WHEN** 英雄在战斗中死亡，且死亡时长已达到该英雄配置的复活时长
- **THEN** 英雄 SHALL 自动复活：位置复位到出生点、血量与蓝量回满、状态回到可行动
- **AND** 系统 SHALL 向该英雄的主人通知英雄已复活

#### Scenario: 未到复活时间时 SHALL 保持死亡与回生态

- **WHEN** 英雄死亡且死亡时长小于配置的复活时长
- **THEN** 英雄 SHALL 保持死亡状态与回生态，SHALL NOT 提前复活

#### Scenario: 死亡单位的心跳 SHALL 不跳过死亡检查

- **WHEN** 战斗心跳驱动一个处于死亡状态的英雄
- **THEN** 该英雄的死亡状态检查 SHALL 被执行，SHALL NOT 因为已死亡而直接跳过本次心跳

#### Scenario: 复活时长 SHALL 取自单位配置而不是硬编码

- **WHEN** 英雄进入回生计时
- **THEN** 复活时长 SHALL 取自该英雄单位配置的战斗属性（n32BaseReliveTime），
  SHALL NOT 使用实现里写死的常量作为兜底

#### Scenario: NPC 死亡 SHALL NOT 走英雄复活链路

- **WHEN** 一个 NPC 在战斗中死亡
- **THEN** 系统 SHALL NOT 对它执行英雄自动复活，NPC 仍走既有的死亡与刷新链路

#### Scenario: 复活 SHALL 回到出生点而不是原地

- **WHEN** 英雄在战场任意位置死亡后自动复活
- **THEN** 英雄的位置 SHALL 被复位到入场时确定的出生点，SHALL NOT 停在死亡时的位置

#### Scenario: 复活 SHALL 同时满血与满蓝

- **WHEN** 英雄自动复活
- **THEN** 血量 SHALL 回满到最大血量，蓝量 SHALL 回满到最大蓝量，SHALL NOT 只恢复血量

#### Scenario: 英雄 SHALL NOT 被被动回生原地复活

- **WHEN** 英雄死亡且身上存在被动回生效果（C++ SSPassitiveEffect_Relive），到达该效果的等待时间
- **THEN** 系统 SHALL NOT 用被动回生把它原地低血复活，英雄 SHALL 继续由死亡复活链路在出生点满血满蓝复活
- **AND** 只有 NPC SHALL 被被动回生进入回生态并复活（对齐 C++ TryCastToNPC 的分支）
