## Why

阶段 4 移植 CCSMatchMgr 时做过一处临时语义替换（已在 MatchMgr 类注释记录）：C++ 用
GetUserBattleInfoEx().GetBattleType() / GetBattleState() 判断玩家是否处于「已组队待匹配」，
而 Java 侧当时没有等价的战斗状态模型，于是用 player.getMatchTeamId() 与 team.isInMatch() 近似表达。

这个近似不够：

1. 表达能力不足。BattleType 有 Free / Room / Match / Guide1 / Guide2，BattleState 有
   Free / Wait / Async / Play，还能承载 battleId 与 battleGrpId。用「有无队伍 + 是否在匹配中」
   无法区分「房间中」「新手引导中」「跨服消息往返中」「战斗中」。
2. 校验失去依据。C++ 的匹配入口校验本应读战斗状态：
   - OnMsgFromGC_AskCreateMatchTeam：GetBattleType() != Free 则拒绝
   - CCSMatchMgr::UserRemoveTeam：BattleType==Match && BattleState==Wait 才允许退出
   - AddOneUser 末尾：ChangeTypeWithState(Match, Wait)
   - 退出 / 解散：Clear(11) / Clear(22) / Clear(33)（带原因码的日志）
   阶段 4 用 teamId/inMatch 顶替后，这些判据在 Java 侧没有真实来源，只是形状相近。

C++ 原件（CentralServer/CSBattleMgr/CSUser.h:8-80）定义完整，值得直接移植而非继续近似。

## What Changes

- 移植 BattleType 枚举：Free / Room / Match / Guide1 / Guide2
- 移植 BattleState 枚举：Free / Wait / Async / Play
- 移植 CCSUserBattleInfo（Java 命名 UserBattleInfo）：字段 type / state / battleId /
  battleGrpId；方法 GetBattleType / GetBattleState / GetBattleID / GetBattleGrpID /
  Clear(reason) / ChangeTypeWithState(type, state=Free) / ChangeState(state) /
  ChangeBattleID / ChangeBattleGrp。Clear 保留「重置为 Free/Free、清 battleId/grpId、
  带原因码记日志」的行为；ChangeTypeWithState 保留 Assert(type != Free) 的语义（改为抛异常）
- 把 UserBattleInfo 挂到 CentralServer 侧用户（UserStatusService / User），使匹配链路可读可写
- 匹配链路接入真实判据，替换阶段 4 的临时语义：
  - AskCreateMatchTeam 入口校验 type == Free
  - 建队成功后 ChangeTypeWithState(Match, Wait)（对应 C++ AddOneUser 末尾）
  - UserRemoveTeam 校验 type == Match && state == Wait；队长解散 Clear(22)、队员退出 Clear(11)
  - 匹配达成时的清理（OnBattleMached 中 Clear(33) 的位置需核对原件）
- 移除 MatchMgr 中基于 getMatchTeamId()/isInMatch() 的近似判断，改读 UserBattleInfo
- 单测覆盖：状态迁移、Clear、各入口校验的通过/拒绝分支

不在本 change 范围：SceneServer 侧 SSBattle.h 的同名 eBattleType_*（属 SS 战斗状态，另一条线）；
房间系统（eBattleType_Room）与新手引导（Guide1/Guide2）的业务逻辑本身——本 change 只移植
状态模型及其在匹配链路的使用。

## Capabilities

### New Capabilities

- `user-battle-state`：CentralServer 侧玩家战斗状态模型——BattleType / BattleState 枚举、
  UserBattleInfo 的状态迁移与带原因码的清除、以及匹配链路以此为判据的校验规则。

### Modified Capabilities

（无。本 change 是对阶段 4 临时语义替换的纠正，不变更已归档 capability 的契约。）

## Impact

- 新增 central-server/.../centralserver/user/ 下的 BattleType / BattleState / UserBattleInfo
- 改造 UserStatusService（或 user/model/User.java）挂载 UserBattleInfo
- 改造 match/mgr/MatchMgr.java：userCreateTeam / userRemoveTeam / teamStartMatch 改读 UserBattleInfo
- 改造 service/MatchmakingService.java：AskCreateMatchTeam 入口校验改读 UserBattleInfo
- 行为影响：匹配入口的拒绝/放行判据更严格且贴合原件，可能出现原先放行、现在被拒绝的情况
- 无 proto 改动、无客户端改动
- 回归：mvn -pl central-server -am test；阶段 1~5 的移植单测与 MatchmakingServiceIdentityTest 需保持通过
