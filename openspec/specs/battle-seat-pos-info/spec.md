# battle-seat-pos-info Specification

## Purpose
约束非房间类型战斗开始后 CentralServer 向客户端下发 `GSToGC.BattleSeatPosInfo`(9) 的行为。
客户端只有收到这条消息才会建立 `PlayerManager.LocalAccount`；缺失时选英雄界面点击英雄会以 null key
查 `heroSureSelectDic` 并抛 `ArgumentNullException(key)`，且选英雄请求（16505/16506）根本发不出去。
（移植来源：C++ `CCSBattle::Start()`，`cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:91-130`。）

## Requirements

### Requirement: 非房间战斗开始后 SHALL 向每个真人玩家下发 GSToGC.BattleSeatPosInfo(9)
匹配类型（非房间）战斗创建成功后，CentralServer SHALL 向每位真人玩家下发
`GSToGC.BattleSeatPosInfo`（msgId 9，经 `CSToGS.OrderPostToGC` 由 Gate 转发）。
消息 SHALL 覆盖全部参战单位（真人与 AI 补位），每条 `PosInfo` SHALL 携带
`pos / guid / nickname / headid / gold`，并置 `ifmaster=false`、`ifready=true`；
AI 条目的 `gold` SHALL 为 0。`pos` 与 `guid` SHALL 与下发到 SceneServer 的
`CSToSS.CreateBattle` 中对应单位的 `seat` / `guid` 完全一致。

#### Scenario: 1 名真人 + 5 个 AI 补位
- **WHEN** 匹配达成并成功创建战斗（真人 seat=1，AI 占 seat 2..6）
- **THEN** 下发的 BattleSeatPosInfo SHALL 含 6 条 PosInfo
- **AND** 真人条目 pos=1、guid=玩家 userId、nickname=玩家昵称、ifmaster=false、ifready=true
- **AND** AI 条目 pos=2..6、guid=900000000+seat、nickname=`AI-<seat>`、gold=0、ifready=true

#### Scenario: 座位号与 CreateBattle 一致
- **WHEN** 同一批参战单位既下发 CreateBattle 给 SceneServer、又下发 BattleSeatPosInfo 给客户端
- **THEN** 两条消息中同一单位的 (seat, guid) SHALL 相同，客户端座位显示 SHALL NOT 与服务端错位

#### Scenario: 客户端可据此建立本地账号
- **WHEN** 客户端收到 BattleSeatPosInfo 且其中存在与本地玩家同 guid 的条目
- **THEN** `PlayerManager.LocalAccount` SHALL 被赋值，选英雄界面点击英雄 SHALL NOT 抛
  `ArgumentNullException(key)`，客户端 SHALL 发出 16505 TrySelectHero
