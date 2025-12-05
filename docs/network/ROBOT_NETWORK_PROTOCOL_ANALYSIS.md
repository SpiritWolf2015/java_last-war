# C++ Robot网络消息协议分析

## 概述

本文档详细分析了C++游戏服务器系统中的Robot项目的网络消息协议，包括Robot与各服务器之间的通信。Robot是一个模拟客户端的程序，用于测试服务器功能和性能。

## Robot系统架构

```
Robot ←→ BalanceServer (BS)
Robot ←→ LoginServer (LS)
Robot ←→ GateServer (GS)
Robot ←→ SceneServer (SS)
```

Robot模拟真实客户端的行为，通过多个阶段连接不同的服务器：
1. 首先连接LoginServer进行认证
2. 然后连接BalanceServer获取GateServer地址
3. 接着连接GateServer进行游戏登录
4. 最后连接SceneServer进行战斗

## Robot接收的消息协议

### 1. 来自LoginServer的消息

| 消息ID | 消息名称 | 处理函数 | 功能描述 |
|--------|----------|----------|----------|
| 512 | eMsgToGCFromLS_NotifyLoginResult | OnMsg_NotifySdkLoginResult | LS登录返回结果（失败重新走LS登录） |
| 513 | eMsgToGCFromLS_NotifyServerBSAddr | OnMsg_NotifyServerAddr | LS登录返回BS列表（开始连接BS） |

### 2. 来自BalanceServer的消息

| 消息ID | 消息名称 | 处理函数 | 功能描述 |
|--------|----------|----------|----------|
| 203 | eMsgToGCFromBS_AskGateAddressRet | OnMsg_NotifyGateServerInfo | BS登录成功并分配了GS（开始连接GS） |
| 204 | eMsgToGCFromBS_OneClinetLoginCheckRet | OnMsg_OneClinetLoginCheckRet | BS登录返回是否成功（失败重新走LS登录） |

### 3. 来自GateServer的消息

| 消息ID | 消息名称 | 处理函数 | 功能描述 |
|--------|----------|----------|----------|
| 1 | eMsgToGCFromGS_GCAskPingRet | OnMsgFromGS_GCAskPingRet | GS的Ping响应 |
| 5 | eMsgToGCFromGS_GCAskRet | OnMsgFromGS_GCAskRetError | GS的通用响应 |
| 7 | eMsgToGCFromGS_NotifyHeroList | OnMsgFromGS_NotifyHeroList | 通知英雄列表 |
| 8 | eMsgToGCFromGS_NotifyBattleBaseInfo | OnMsgFromGS_NotifyBattleBaseInfo | 通知战斗基本信息 |
| 9 | eMsgToGCFromGS_NotifyBattleSeatPosInfo | OnMsgFromGS_NotifyBattleSeatPosInfo | 通知战斗座位位置信息 |
| 10 | eMsgToGCFromGS_NotifyBattleStateChange | OnMsgFromGS_NotifyBattleStateChange | 通知战斗状态变化 |
| 11 | eMsgToGCFromGS_NotifyCurBattleChange | OnMsgFromGS_NotifyCurBattleChange | 通知当前战斗变化 |
| 12 | eMsgToGCFromGS_NotifyGameObjectAppear | OnMsgFromGS_NotifyGamgObjectAppear | 通知游戏对象出现 |
| 13 | eMsgToGCFromGS_NotifyGameObjectDisappear | OnMsgFromGS_NotifyGameObjectDisappear | 通知游戏对象消失 |
| 14 | eMsgToGCFromGS_NotifyGameObjectFreeState | OnMsgFromGS_NotifyGameObjectFreeState | 通知游戏对象自由状态 |
| 15 | eMsgToGCFromGS_NotifyGameObjectRunState | OnMsgFromGS_NotifyGameObjectRunState | 通知游戏对象奔跑状态 |
| 17 | eMsgToGCFromGS_NotifyGameObjectPrepareSkillState | OnMsgFromGS_NotifyGameObjectPrepareSkillState | 通知游戏对象准备技能状态 |
| 18 | eMsgToGCFromGS_NotifyGameObjectReleaseSkillState | OnMsgFromGS_NotifyGameObjectReleaseSkillState | 通知游戏对象释放技能状态 |
| 19 | eMsgToGCFromGS_NotifyGameObjectDeadState | OnMsgFromGS_NotifyGameObjectDeadState | 通知游戏对象死亡状态 |
| 21 | eMsgToGCFromGS_NotifyBattleHeroInfo | OnMsgFromGS_NotifyBattleHeroInfo | 通知战斗英雄信息 |
| 22 | eMsgToGCFromGS_BagRunesInfoChange | - | 背包符文信息变化（无处理函数） |
| 24 | eMsgToGCFromGS_ChatInRoom | - | 房间聊天（无处理函数） |
| 26 | eMsgToGCFromGS_NotifyHPChange | OnMsg_NotifyHPChange | 通知生命值变化 |
| 27 | eMsgToGCFromGS_NotifyMPChange | OnMsg_NotifyMPChange | 通知魔法值变化 |
| 28 | eMsgToGCFromGS_NotifyTryToChooseHero | OnMsgFromGS_NotifyBattleTryHeroInfo | 通知尝试选择英雄 |
| 31 | eMsgToGCFromGS_NotifyFightPropertyInfo | OnMsgFromGS_NotifyFightPropertyInfo | 通知战斗属性信息 |
| 34 | eMsgToGCFromGS_NotifyHPInfo | OnMsgFromGS_NotifyHPInfo | 通知生命值信息 |
| 35 | eMsgToGCFromGS_NotifyMPInfo | OnMsgFromGS_NotifyMPInfo | 通知魔法值信息 |
| 36 | eMsgToGCFromGS_NotifyHeroInfo | OnMsg_NotifyHeroInfo | 通知英雄信息 |
| 37 | eMsgToGCFromGS_NotifyBuffInfo | - | 通知Buff信息（无处理函数） |
| 38 | eMsgToGCFromGS_NotifyBuffRemove | - | 通知Buff移除（无处理函数） |
| 39 | eMsgToGCFromGS_NotifySkillInfo | OnMsgFromGS_NotifySkillInfo | 通知技能信息 |
| 40 | eMsgToGCFromGS_NotifyBattleFinish | - | 通知战斗结束（无处理函数） |
| 41 | eMsgToGCFromGS_NotifyExpInfo | OnMsg_NotifyExp | 通知经验信息 |
| 42 | eMsgToGCFromGS_NotifyHeroLevelInfo | OnMsgFromGS_NotifyLevelInfo | 通知英雄等级信息 |
| 44 | eMsgToGCFromGS_NotifyAbsorbMonsterResult | OnMsg_NotifyAbsorbMonsterResult | 通知吸收怪物结果 |
| 46 | eMsgToGCFromGS_NotifyUserGameInfo | OnMsgFromGS_NotifyUserBaseInfo | 通知用户游戏信息 |
| 47 | eMsgToGCFromGS_NotifyHeroKills | - | 通知英雄击杀数（无处理函数） |
| 48 | eMsgToGCFromGS_NotifyCurDeadTimes | OnMsgFromGS_NotifyCurDeadTimes | 通知当前死亡次数 |
| 49 | eMsgToGCFromGS_NotifyCurCP | OnMsgFromGS_NotifyCurCP | 通知当前CP |
| 51 | eMsgToGCFromGS_NotifyFuryValue | OnMsgFromGS_NotifyFury | 通知怒气值 |
| 52 | eMsgToGCFromGS_NotifyFuryState | - | 通知怒气状态（无处理函数） |
| 53 | eMsgToGCFromGS_NotifyHeroRebornTimes | OnMsgFromGS_NotifyHeroRebornTimes | 通知英雄重生次数 |
| 54 | eMsgToGCFromGS_NotifyBuyRebornSuccess | - | 通知购买重生成功（无处理函数） |
| 57 | eMsgToGCFromGS_BroadCurBattleResult | OnMsgFromGS_NotifyBroadBuildingDestroyByWho | 广播当前战斗结果 |
| 58 | eMsgToGCFromGS_BroadBuildingDestroyByWho | OnMsgFromGS_NotifyBroadBuildingDestroyByWho | 广播建筑被谁摧毁 |
| 62 | eMsgToGCFromGS_NotifyLeaveBattleSuccess | OnMsg_NotifyLeaveBattleSuccess | 通知离开战斗成功 |
| 67 | eMsgToGCFromGS_NotifyGameObjectReleaseSkill | - | 通知游戏对象释放技能（无处理函数） |
| 68 | eMsgToGCFromGS_NotifyGameObjectSkillCD | - | 通知游戏对象技能冷却（无处理函数） |
| 82 | eMsgToGCFromGS_NotifyPassitiveSkillLoad | OnMsg_NotifyPassitiveSkillLoad | 通知被动技能加载 |
| 83 | eMsgToGCFromGS_NotifyPassitiveSkillUnload | OnMsg_NotifyPassitiveSkillUnLoad | 通知被动技能卸载 |
| 89 | eMsgToGCFromGS_NotifyHeroGoodsInfo | OnMsg_NotifyGoodsInfo | 通知英雄物品信息 |
| 92 | eMsgToGCFromGS_NotifyBattleAllUserInfo | - | 通知战斗所有用户信息（无处理函数） |
| 93 | eMsgToGCFromGS_NotifyUserBeAddedFirendInfo | - | 通知用户被添加好友信息（无处理函数） |
| 94 | eMsgToGCFromCS_NotifyDefaultHeros | - | 通知默认英雄（无处理函数） |
| 95 | eMsgToGCFromGS_NotifyOBAppear | - | 通知观察者出现（无处理函数） |
| 96 | eMsgToGCFromGS_NotifyKillNPC | - | 通知击杀NPC（无处理函数） |
| 97 | eMsgToGCFromGS_NotifyAltarBSOk | - | 通知祭坛BS完成（无处理函数） |
| 98 | eMsgToGCFromGS_NotifySkillUpLv | - | 通知技能升级（无处理函数） |

## Robot发送的消息协议

### 1. 发送给LoginServer的消息

| 消息函数 | 协议文件 | 消息名称 | 功能描述 |
|---------|----------|----------|----------|
| AskLogin | GCToLS.proto | eMsgToLSFromGC_AskLogin | 登录认证请求 |

### 2. 发送给GateServer的消息

| 消息函数 | 协议文件 | 消息名称 | 功能描述 |
|---------|----------|----------|----------|
| AskCompleteUserInfo | GCToCS.proto | eMsgToGSToCSFromGC_AskComleteUserInfo | 补充用户信息 |
| AskCreateMatchTeam | GCToCS.proto | eMsgToGSToCSFromGC_AskCreateMatchTeam | 创建匹配队伍 |
| AskStartMatch | GCToCS.proto | eMsgToGSToCSFromGC_AskStartMatch | 开始匹配 |
| AskReEnterRoom | GCToCS.proto | eMsgToGSToCSFromGC_AskReEnterRoom | 请求重进房间 |
| AskMatchTeamList | GCToCS.proto | eMsgToGSToCSFromGC_RequestMatchTeamList | 请求匹配队伍列表 |
| AskRoomList | GCToCS.proto | eMsgToGSToCSFromGC_AskRoomList | 请求房间列表 |
| AskCreateRoom | GCToCS.proto | eMsgToGSToCSFromGC_AskCreateRoom | 创建房间 |
| AskAddRoom | GCToCS.proto | eMsgToGSToCSFromGC_AskAddRoom | 加入房间 |
| AskLeaveRoom | GCToCS.proto | eMsgToGSToCSFromGC_AskLeaveRoom | 离开房间 |
| AskChangeRoomSeat | GCToCS.proto | eMsgToGSToCSFromGC_AskChangeRoomSeat | 更换房间座位 |
| AskReadyRoom | GCToCS.proto | eMsgToGSToCSFromGC_AskReadyRoom | 房间准备 |
| AskCancelRoom | GCToCS.proto | eMsgToGSToCSFromGC_AskCancelRoom | 取消房间准备 |
| AskStartRoom | GCToCS.proto | eMsgToGSToCSFromGC_AskStartRoom | 开始房间游戏 |
| AskReward | GCToCS.proto | eMsgToGSToCSFromGC_UserAskGetCLReward | 请求领取签到奖励 |
| AskGMCmd | GCToCS.proto | eMsgToGSToCSFromGC_GmCmd | GM命令 |

### 3. 发送给SceneServer的消息

| 消息函数 | 协议文件 | 消息名称 | 功能描述 |
|---------|----------|----------|----------|
| AskAlwaysAutoAtk | GCToSS.proto | - | 设置自动攻击 |
| AskAbsorb | GCToSS.proto | - | 吸收怪物 |
| AskReportAltarStrawSolder | GCToSS.proto | - | 报告祭坛稻草士兵 |
| AskEnterBattle | GCToSS.proto | - | 进入战斗 |
| AskTrySelectHero | GCToSS.proto | - | 尝试选择英雄 |
| AskSelectHero | GCToSS.proto | - | 选择英雄 |
| AskLoadMapComplete | GCToSS.proto | - | 地图加载完成 |
| AskUseSkill | GCToSS.proto | - | 使用技能 |
| AskMoveTo | GCToSS.proto | - | 移动到指定位置 |

## Robot状态流程

### 1. 登录状态流程

```
RLS_None → RLS_LsConnecting → RLS_LsConnected → RLS_LsAskLogin → RLS_LsHadGetBsAddress 
→ RLS_BsConnecting → RLS_BsConnected → RLS_BsAskLogin → RLS_BsHadGetGsAddress 
→ RLS_GsConnecting → RLS_GsConnected → RLS_GsAskLogin → RLS_GsHadGetBaseInfo
```

### 2. 战斗状态流程

```
RBS_None → RBS_InRoomAsMaster/RBS_InRoomAsPlayer → RBS_InRoomAsMasterStart/RBS_InRoomAsPlayerReady
→ RBS_InTeamAsMaster/RBS_InTeamAsPlayer → RBS_InTeamAsMasterMatch/RBS_InTeamAsPlayerMatch
→ RBS_InBattleNow
```

### 3. 战斗场景状态流程

```
eSSBS_SelectHero → eSSBS_SelectRune → eSSBS_Loading → eSSBS_Playing → eSSBS_Finished
```

## Robot的AI系统

Robot包含了多种AI系统，用于模拟玩家的行为：

1. **PlayerMoveAI** - 移动AI，控制角色移动
2. **PlayerAtkAI** - 攻击AI，控制攻击行为
3. **PlayerOccupyAI** - 占领AI，控制占领资源点
4. **AbsorbAI** - 吸收AI，控制吸收怪物
5. **ReportAltarStrawSolderAI** - 祭坛稻草士兵AI

## Robot的主要功能模块

1. **连接管理** - 管理与各服务器的连接
2. **消息处理** - 处理来自各服务器的消息
3. **状态管理** - 管理Robot的各种状态
4. **AI系统** - 实现各种AI行为
5. **配置管理** - 管理Robot的配置信息

## 总结

Robot项目是一个功能完善的测试客户端，模拟了真实玩家的各种行为：

1. **完整的登录流程** - 从LoginServer认证到最终进入游戏的完整流程
2. **多种游戏模式** - 支持匹配对战、房间对战等多种游戏模式
3. **丰富的战斗行为** - 包含移动、攻击、技能使用等多种战斗行为
4. **状态管理** - 完善的状态管理机制，确保行为的连贯性
5. **AI系统** - 多种AI系统，模拟不同类型的玩家行为

通过分析Robot项目的网络消息协议，可以更好地理解整个游戏服务器系统的消息流转和业务逻辑，对于评估Java移植进度和确保功能一致性具有重要参考价值。