# battle-base-info-source Specification

## Purpose

锁定 `GSToGC.BattleBaseInfo`(8) 的唯一来源与建战时序：对齐 C++ `CCSBattle::Start()` 与 `SSBattleMgr_CSMsg.cpp:262-280`，CentralServer 只下发座位表(9)，「可以进战」通知由 SceneServer 在 netinfo 登记、玩家入战与 owner 线程启动之后下发，从而让客户端首次 `AskEnterBattle` 不依赖重试。

## Requirements

### Requirement: NotifyBattleBaseInfo(8) SHALL 只由 SceneServer 建战成功后下发，CentralServer SHALL NOT 在 createBattle 中提前下发（对齐 C++ SSBattleMgr_CSMsg）

`MatchmakingService.createBattle` 与 `GuideBattleCreationService.create` SHALL 只下发 `GSToGC.BattleSeatPosInfo`(9)，`GSToGC.BattleBaseInfo`(8) SHALL 仅由 `BattleMessageService.sendBattleBaseInfo` 在 `updateUserNetInfo` / `addPlayerToBattle` / `startBattle` 完成之后经 `SSToGS.OrderPostToGC` 下发，与 C++ `CSBattle.cpp:123-180`、`cpp_lastwar/CentralServer` 零命中及 `SSBattleMgr_CSMsg.cpp:262-280` 一致。

#### Scenario: 客户端首次 AskEnterBattle 不依赖重试（D1）
- **WHEN** 匹配达成后 CS 发 `CSToSS.CreateBattle`，SS 完成建战装配并下发 `NotifyBattleBaseInfo`(8)
- **THEN** 客户端收到 msg 8 后发出的第一次 `AskEnterBattle`(16386) SHALL 能被 `ReportGCMsgHandler.resolveGuidByNetInfo` 解析出 guid
- **AND THEN** SHALL NOT 因 netinfo 未登记而回 `AskRet(2)`，客户端 SHALL NOT 需要 254ms 后重试

#### Scenario: 座位表下发不受影响（D1）
- **WHEN** `createBattle` 删除 CS 侧 msg 8 下发后执行
- **THEN** 每个真人玩家 SHALL 仍收到 `NotifyBattleSeatPosInfo`(9)，组包内容、`CSToSS.CreateBattle` 组包、实例选择、`registerBattleSnapshot` 与 `markPlayersAsync` SHALL NOT 改变

#### Scenario: 时序破坏可观测（D2）
- **WHEN** `ReportGCMsgHandler` 收到 `AskEnterBattle` 但 `(gsid,nsid)` 解析不到 guid
- **THEN** SHALL 记录 WARN 并回 `AskRet(2)` 作为防御性兜底
- **AND THEN** 该分支 SHALL NOT 被视作正常竞态或靠客户端重试覆盖

#### Scenario: 引导战同样不下发 msg 8（D1）
- **WHEN** `GuideBattleCreationService.create` 成功下发 `CSToSS.CreateBattle` 后
- **THEN** SHALL 只经 `CSToGS.OrderPostToGC`(24581) 下发一份 `NotifyBattleSeatPosInfo`(9)
- **AND THEN** SHALL NOT 下发 `NotifyBattleBaseInfo`(8)，座位表组包、状态推进与 SS 承载计数 SHALL NOT 改变

#### Scenario: 消息 ID 唯一归属（A5）
- **WHEN** 全库检索 `GSToGC.BattleBaseInfo` 的下发构造点
- **THEN** SHALL 只有 `BattleMessageService.sendBattleBaseInfo` 一处构造并下发
- **AND THEN** `MatchmakingService` 与 `GuideBattleCreationService` SHALL NOT 保留 `sendBattleBaseInfo` 方法或 `CSToGS.OrderPostToGC`(24581) 的 msg 8 构造
