# battle-id-allocation Specification

## Purpose

约定跨进程 `battleId` 的分配规则与 CS↔SS 对账语义，对齐 C++
`CCSBattleMgr::GenerateBattleID()`（`CentralServer/CSBattleMgr/CSBattleMgr.h:41`）、
`CSSBattleMgr::OnMsgFromCS_CreateBattle`（`SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:26`）与
`SSToCS::SyncAllBattleInfo` 对账（`SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp:17-36` →
`CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`）。

本 spec 只约束**跨进程**的 `battleId`；battle **内**的 objguid / effectId 由
`battle-object-id-allocation` 约束，两者正交。

## ADDED Requirements

### Requirement: battleId SHALL 由 CentralServer 单点分配

`battleId` SHALL 且 SHALL ONLY 由 CentralServer 在建战时刻分配，并随
`CSToSS.CreateBattle` 下发给 SceneServer（对齐 `CSBattle.cpp:93`）。
除该发号点外，任何进程 SHALL NOT 产生新的 `battleId`。

#### Scenario: 匹配建战发号
- **WHEN** 匹配达成并进入建战流程
- **THEN** CentralServer SHALL 分配一个新 battleId 并随 `CSToSS.CreateBattle` 下发

#### Scenario: 房间建战复用同一发号点
- **WHEN** 房间开战进入建战流程
- **THEN** CentralServer SHALL 从**同一个**发号器取号，SHALL NOT 使用房间专属号段

#### Scenario: 引导建战复用同一发号点
- **WHEN** 引导（`eBattleType_Guide1`）进入建战流程
- **THEN** CentralServer SHALL 从同一个发号器取号（对齐 `CSUserMgr_GCGuideMsg.cpp:87`）

### Requirement: 发号器 SHALL 是进程内单一计数器，取值单调递增

发号器 SHALL 表现为「前自增的进程内计数器」：初值 0，首个发出的 `battleId` SHALL 为 1，
其后严格递增，且在进程生命周期内 SHALL NOT 复用已发出的值
（对齐 `++m_un64MaxBattleID`，`CSBattleMgr.h:41` / `CSBattleMgr.cpp:21`）。
发号器 SHALL NOT 依赖外部持久化；重启后从初值开始，由对账（见下）拉高。

#### Scenario: 连续建战取到递增且不重复的 battleId
- **WHEN** CentralServer 连续建三场战斗
- **THEN** 三个 battleId SHALL 两两不同且严格递增

#### Scenario: 重启后由对账拉高而非从 1 重新发号
- **WHEN** CentralServer 重启后（计数回到初值）收到 SceneServer 上报的 `maxbattleid = 500`
- **THEN** 下一个发出的 battleId SHALL 大于 500

### Requirement: SceneServer SHALL NOT 生成 battleId

SceneServer SHALL NOT 持有任何 `battleId` 发号能力（计数器、随机值、时间戳等），
SHALL NOT 在缺少下发值时自行补号。其战斗表键与 actor 路由键 SHALL 一律取自 CS 下发值
（对齐 `SSBattleMgr_CSMsg.cpp:38-40/46-52` 与 `BattleLogicThreadActor.cpp:54/80`）。

#### Scenario: 缺少 battleId 的 CreateBattle 被拒绝
- **WHEN** SceneServer 收到 `CSToSS.CreateBattle` 且 `battleid` 缺失或 <= 0
- **THEN** SceneServer SHALL 拒绝建战并回 `SSToCS.CreateBattleResponse` 失败
- **AND** SHALL NOT 使用本地值补号

#### Scenario: 重复 battleId 被拒绝
- **WHEN** SceneServer 收到 `CSToSS.CreateBattle` 且该 battleId 已存在对应战斗
- **THEN** SceneServer SHALL 拒绝建战（保留既有战斗）并记录告警
- **AND** SHALL NOT 覆盖或重建该战斗

### Requirement: SceneServer SHALL NOT 为未知 battleId 凭空创建战斗

SceneServer SHALL NOT 为未知 battleId 凭空创建战斗：对任何携带 `battleId` 的战斗消息
（进入战斗、选英雄、上下线通知等），若该 battleId 在本进程没有对应战斗，
SceneServer SHALL 拒绝该消息、SHALL NOT 新建占位战斗，SHALL 记录一条含 battleId 的告警
（对齐 C++ `BattleLogicThreadActor.cpp:84` 对未知 battleId 直接 `break` 丢弃的语义；
Java 只补一条告警日志，不改变「不凭空建战」的行为）。

#### Scenario: 进入战斗消息早于建战消息到达
- **WHEN** SceneServer 收到某 battleId 的进入战斗请求，而该 battleId 尚无战斗
- **THEN** SceneServer SHALL NOT 创建占位战斗
- **AND** SHALL 拒绝该请求并记录含 battleId 的告警

### Requirement: 与 CentralServer 建链或重连成功后，SceneServer SHALL 上报战斗对账信息

SceneServer 与 CentralServer 建立连接（含重连）后 SHALL 立即上报 `SSToCS.SyncAllBattleInfo`
（msgId 8229），其中：
`playbattle` SHALL 只含**进行中**的战斗；`maxbattleid` SHALL 取本进程**见过的最大 battleId**
（不限于进行中的）
（对齐 `SSBattleMgr_MsgPoster.cpp:17-36`，由 `SSBattleMgr.cpp:121-122` 的
`EVT_SS2CS_SyncAllGameInfo` 触发）。

#### Scenario: 重连后上报活着的战斗与最大号
- **WHEN** SceneServer 上有 3 场进行中战斗、1 场已结束战斗（最大 battleId = 42），且与 CS 重连成功
- **THEN** `playbattle` SHALL 含且仅含那 3 个进行中 battleId
- **AND** `maxbattleid` SHALL 为 42

### Requirement: CentralServer SHALL 用上报的最大号续接发号器

CentralServer 收到 `SSToCS.SyncAllBattleInfo` 后，SHALL 将发号器计数抬升到
`max(maxbattleid, 当前计数)`，且 SHALL NOT 因上报而降低计数
（对齐 `CSBattleMgr_SSMsg.cpp:42-45`）。

#### Scenario: 上报值大于当前计数
- **WHEN** 发号器当前计数为 10，收到 `maxbattleid = 500`
- **THEN** 下一个发出的 battleId SHALL 大于 500

#### Scenario: 上报值小于当前计数时不回退
- **WHEN** 发号器当前计数为 900，收到 `maxbattleid = 500`
- **THEN** 下一个发出的 battleId SHALL 大于 900

### Requirement: CentralServer SHALL 清理对账差集中的孤儿战斗

CentralServer 收到 `SSToCS.SyncAllBattleInfo` 后，SHALL 把「自己持有、且未出现在
`playbattle` 中」的战斗判定为孤儿战斗，SHALL 结束并清除它们（对齐
`CSBattleMgr_SSMsg.cpp:31-40` 的 `OnFinish(NULL)` + erase + delete）。
出现在 `playbattle` 中的战斗 SHALL 保持不变。

#### Scenario: SS 上已消失的战斗被结算清除
- **WHEN** CentralServer 持有 battleId 7 与 8，收到的 `playbattle` 只含 8
- **THEN** battleId 7 SHALL 被结束并从 CS 战斗表移除
- **AND** battleId 8 SHALL 保持不变

#### Scenario: SS 仍在进行中的战斗不被误清
- **WHEN** CentralServer 持有 battleId 7 与 8，收到的 `playbattle` 含 7 与 8
- **THEN** 两场战斗 SHALL 均保持不变
