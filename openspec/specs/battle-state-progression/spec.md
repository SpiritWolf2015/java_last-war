# battle-state-progression Specification

## Purpose
TBD - created by archiving change align-cpp-battle-state-progression. Update Purpose after archive.
## Requirements
### Requirement: 下发建战请求前 SHALL 把玩家战斗状态推进为「异步中」
在向 SceneServer 下发建战请求之前，系统 SHALL 把该战斗内玩家的战斗状态置为「异步中」并记录战斗 ID。

#### Scenario: 下发前推进到异步中
- **WHEN** 一场战斗即将被下发到 SceneServer
- **THEN** 该战斗内每位玩家的战斗状态 SHALL 被置为「异步中」
- **AND** 每位玩家的战斗 ID SHALL 被记为本次战斗

#### Scenario: 前置状态不是等待时告警但不中断
- **WHEN** 下发建战前某玩家的战斗状态不是「等待」
- **THEN** SHALL 记录可用于定位的 warn 日志
- **AND** SHALL NOT 因此中断建战下发

### Requirement: 建战下发失败 SHALL 把玩家状态回滚到大厅
建战请求未能发出时，系统 SHALL 把已推进为「异步中」的玩家回滚到「空闲 / 空闲」并清除战斗 ID，SHALL NOT 把其战斗类型固定为某一种战斗类型。

#### Scenario: 发送失败后回滚
- **WHEN** 建战请求发送失败
- **THEN** 该战斗内玩家的战斗类型与状态 SHALL 回到「空闲 / 空闲」
- **AND** 其战斗 ID SHALL 被清零
- **AND** 房间战或引导战的玩家 SHALL NOT 被改成「匹配」类型

### Requirement: SceneServer 确认建战成功 SHALL 把玩家状态推进为「战斗中」
收到 SceneServer 的建战成功回包后，系统 SHALL 把该战斗内玩家的战斗状态置为「战斗中」。

#### Scenario: 确认成功后进入战斗中
- **WHEN** 收到该战斗的建战成功回包
- **AND** 其中某玩家的战斗状态为「异步中」
- **THEN** 该玩家的战斗状态 SHALL 被置为「战斗中」

#### Scenario: 回包指向不存在的战斗时不改动任何玩家
- **WHEN** 收到的建战回包指向一个不存在的战斗
- **THEN** SHALL NOT 修改任何玩家的战斗状态

### Requirement: SceneServer 确认建战失败 SHALL 回滚玩家状态并清理战斗
收到建战失败回包时，系统 SHALL 把该战斗内玩家回滚到「空闲 / 空闲」并清除战斗 ID，同时移除该战斗。

#### Scenario: 确认失败后回滚并清理
- **WHEN** 收到该战斗的建战失败回包
- **THEN** 该战斗内玩家的战斗类型与状态 SHALL 回到「空闲 / 空闲」且战斗 ID 被清零
- **AND** 该战斗 SHALL 从本进程战斗表中移除

### Requirement: 状态推进 SHALL 只作用于真实玩家且不触发结算
状态推进与回滚 SHALL 只处理真实玩家，SHALL NOT 产生奖励/成就/战绩写入，SHALL NOT 通知 SceneServer。

#### Scenario: 推进不结算
- **WHEN** 玩家状态被推进为「异步中」或「战斗中」
- **THEN** SHALL NOT 产生任何结算或战绩写入
- **AND** SHALL NOT 向 SceneServer 发送额外通知

