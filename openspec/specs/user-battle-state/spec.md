# user-battle-state Specification

## Purpose
CentralServer 侧玩家战斗状态模型（`BattleType` / `BattleState` / `UserBattleInfo`，对应 C++ `CCSUserBattleInfo`）
及其在匹配链路中的准入判据。

## Requirements

### Requirement: CentralServer 侧玩家 SHALL 具备 C++ 语义的战斗状态模型

CentralServer 侧每个玩家 SHALL 持有一个 `UserBattleInfo`（对应 C++ `CCSUserBattleInfo`），
包含 `BattleType`（Free / Room / Match / Guide1 / Guide2）与 `BattleState`（Free / Wait / Async / Play），
以及 `battleId` / `battleGrpId`。状态迁移 SHALL 通过 `changeTypeWithState` / `changeState` /
`changeBattleId` / `changeBattleGrp` 完成；`changeTypeWithState(Free)` 属于使用错误，
SHALL 抛 `IllegalStateException`（对应 C++ `Assert(type != eBattleType_Free)`）。

#### Scenario: 建队后进入 Match + Wait
- **WHEN** 玩家成功创建或加入匹配队伍
- **THEN** 其 `BattleType` SHALL 变为 Match、`BattleState` SHALL 变为 Wait

#### Scenario: ChangeTypeWithState(Free) 报错
- **WHEN** 以 `BattleType.Free` 调用 `changeTypeWithState`
- **THEN** SHALL 抛 `IllegalStateException`，SHALL NOT 静默修改状态

### Requirement: 清除状态 SHALL 带原因码并记录日志

`UserBattleInfo.clear(reason)` SHALL 把 `BattleType` / `BattleState` 重置为 Free/Free、
清空 `battleId` 与 `battleGrpId`，并在日志中带上原因码。匹配链路使用的原因码 SHALL 与 C++ 一致：
队员退出 = 11、队长解散 = 22、队伍作废 = 33。

#### Scenario: 队员退出
- **WHEN** 非队长玩家退出匹配队伍
- **THEN** SHALL 以原因码 11 清除其战斗状态

#### Scenario: 队长解散
- **WHEN** 队长解散队伍
- **THEN** 队内所有玩家 SHALL 以原因码 22 清除战斗状态

#### Scenario: 清除后回到初始态
- **WHEN** 调用 `clear(reason)`
- **THEN** `BattleType` / `BattleState` SHALL 为 Free/Free，`battleId` / `battleGrpId` SHALL 为 0

### Requirement: 匹配链路 SHALL 以 UserBattleInfo 为判据

匹配链路的入口校验 SHALL 读取 `UserBattleInfo`，SHALL NOT 使用 `getMatchTeamId()` /
`isInMatch()` 之类的近似表达：
建队 / 入队 SHALL 要求 `BattleType == Free`；退出队伍 SHALL 要求
`BattleType == Match && BattleState == Wait`。

匹配列表准入（邀请补位 `AddInvitePlayer`）SHALL 要求 `BattleState == Free`；
本 change 不实现该条——C++ 中邀请推送(230)分支被 `if (false && ...)` 屏蔽，Java 无 8288 入口，
该路径两端均不可达（见 design 决策 6），待邀请补位链整体移植时接入。

#### Scenario: 非 Free 玩家建队被拒绝
- **WHEN** 玩家的 `BattleType != Free` 时请求创建匹配队伍
- **THEN** SHALL 拒绝，SHALL NOT 创建队伍

#### Scenario: 非 Match+Wait 玩家退出被拒绝
- **WHEN** 玩家的 `BattleType != Match` 或 `BattleState != Wait` 时请求退出队伍
- **THEN** SHALL 拒绝

#### Scenario: 非空闲玩家不进入匹配列表（待邀请补位链移植后生效）
- **WHEN** 玩家的 `BattleState != Free` 且邀请补位链已移植
- **THEN** SHALL NOT 被加入匹配列表
