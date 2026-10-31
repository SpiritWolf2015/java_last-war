# battle-reconciliation Specification

## Purpose
TBD - created by archiving change align-cpp-reconcile-ss-ownership. Update Purpose after archive.
## Requirements
### Requirement: 对账清理孤儿战斗 SHALL 只处理上报方 SceneServer 名下的战斗
收到某台 SceneServer 的对账上报时，系统 SHALL 只把「归属该 SceneServer」的战斗纳入孤儿差集，SHALL NOT 清理归属其它 SceneServer 的战斗。

#### Scenario: 只清上报方名下的孤儿
- **WHEN** 上报方 SS 的 ID 为 2，CS 上同时存在归属 SS 2 与 SS 3 的战斗
- **THEN** 只有归属 SS 2 且不在上报的 `playbattle` 中的战斗 SHALL 被判为孤儿
- **AND** 归属 SS 3 的战斗 SHALL 全部保留，即使它们不在本次上报的 `playbattle` 中

#### Scenario: 上报的进行中战斗被保留
- **WHEN** 某战斗归属上报方 SS 且出现在上报的 `playbattle` 中
- **THEN** 该战斗 SHALL NOT 被清除

### Requirement: 归属未知时 SHALL 跳过清理而不是按全集清理
当上报方身份未知或战斗的 SS 归属未登记时，系统 SHALL 跳过该战斗的孤儿清理并记录告警，SHALL NOT 因为无法判定归属就按「全部战斗」处理。

#### Scenario: 上报方身份未知时跳过清理
- **WHEN** 收到对账上报但无法判定上报方 SS 的身份
- **THEN** SHALL NOT 清除任何战斗
- **AND** SHALL 记录可用于定位的 warn 日志

#### Scenario: 战斗归属未登记时跳过该战斗
- **WHEN** 某战斗尚未登记 SS 归属
- **THEN** 该战斗 SHALL 被排除在孤儿差集之外
- **AND** SHALL NOT 被清除

### Requirement: battleId 续号 SHALL 不受归属过滤影响
对账上报的 `maxbattleid` 抬升发号器 SHALL 对全局生效，SHALL NOT 因为归属过滤而跳过或收窄。

#### Scenario: 无本 SS 战斗时仍续号
- **WHEN** 上报方 SS 名下没有任何战斗，但上报了较高的 `maxbattleid`
- **THEN** 发号器 SHALL 被抬到该值
- **AND** 后续发号 SHALL 大于该值

#### Scenario: 更小的上报值不回退计数
- **WHEN** 上报的 `maxbattleid` 小于发号器当前计数
- **THEN** 发号器计数 SHALL 保持不变

### Requirement: 孤儿清理 SHALL NOT 触发结算且不通知 SceneServer
孤儿战斗的清除 SHALL 只做本进程战斗表移除与玩家归属解除，SHALL NOT 触发奖励/成就/战绩结算，SHALL NOT 向 SceneServer 发送战斗结束通知。

#### Scenario: 清理孤儿不结算
- **WHEN** 一场战斗被判为孤儿并清除
- **THEN** SHALL NOT 产生任何结算或战绩写入
- **AND** SHALL NOT 向 SceneServer 下发战斗结束消息

