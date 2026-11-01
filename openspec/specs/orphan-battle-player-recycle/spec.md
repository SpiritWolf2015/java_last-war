# orphan-battle-player-recycle Specification

## Purpose
TBD - created by archiving change align-cpp-recreate-match-on-orphan. Update Purpose after archive.
## Requirements
### Requirement: 清除孤儿战斗时 SHALL 把其玩家的战斗状态回收到可再玩状态
当一场战斗被判为孤儿并清除时，系统 SHALL 把该战斗内玩家的战斗类型与状态重置为「可再次参与匹配或建房」的状态，SHALL NOT 让玩家停留在「对局中」状态。

#### Scenario: 匹配战孤儿中的在线玩家回到等待态
- **WHEN** 一场类型匹配的战斗被判为孤儿并清除
- **AND** 其中某玩家当前在线
- **THEN** 该玩家的战斗类型与状态 SHALL 被置为「匹配中 / 等待」
- **AND** 该玩家 SHALL 能再次进入匹配

#### Scenario: 匹配战孤儿中的离线玩家回到空闲态
- **WHEN** 一场类型匹配的战斗被判为孤儿并清除
- **AND** 其中某玩家当前离线
- **THEN** 该玩家的战斗类型与状态 SHALL 被置为「空闲 / 空闲」
- **AND** 系统 SHALL 尽力把该玩家所属队伍移出匹配列表
- **AND** 队伍仍处于匹配中而不可移除时，SHALL 以战斗状态已清空为准，SHALL NOT 因此判定清除失败

#### Scenario: 非匹配类型的孤儿战斗不动玩家状态
- **WHEN** 被清除的孤儿战斗类型不是匹配
- **THEN** SHALL NOT 修改任何玩家的战斗类型与状态

### Requirement: 玩家状态回收 SHALL NOT 触发结算且不通知 SceneServer
孤儿清除路径上的玩家状态回收 SHALL 只重置状态，SHALL NOT 产生奖励/成就/战绩写入，SHALL NOT 向 SceneServer 下发战斗结束消息。

#### Scenario: 回收不结算
- **WHEN** 孤儿战斗的玩家状态被回收
- **THEN** SHALL NOT 产生任何结算或战绩写入
- **AND** SHALL NOT 向 SceneServer 发送战斗结束通知

### Requirement: 战斗类型 SHALL 由战斗对象自带，并在建战时确定
每场战斗 SHALL 自带战斗类型字段并在建战入口写入；孤儿回收的分支判定 SHALL 以该字段为准，SHALL NOT 用玩家侧的瞬时状态反推。

#### Scenario: 建战时写入类型
- **WHEN** 一场匹配战被创建并下发到 SceneServer
- **THEN** 该战斗的战斗类型 SHALL 被记为「匹配」

#### Scenario: 类型未登记的战斗跳过回收
- **WHEN** 被清除的孤儿战斗没有登记战斗类型
- **THEN** SHALL 跳过玩家状态回收
- **AND** SHALL NOT 因此中断清除流程

### Requirement: 依赖缺失时 SHALL 安全跳过而不是失败
当无法取得玩家信息或匹配管理器不可用时，回收 SHALL 跳过对应玩家并继续，SHALL NOT 让孤儿清除流程失败。

#### Scenario: 玩家信息不可得时跳过
- **WHEN** 某玩家的信息对象不可得
- **THEN** 该玩家 SHALL 被跳过
- **AND** 其余玩家 SHALL 继续被回收

