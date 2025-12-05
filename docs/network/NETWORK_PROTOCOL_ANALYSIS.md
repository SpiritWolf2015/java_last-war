# C++服务器网络消息协议分析

## 概述

本文档详细分析了C++游戏服务器系统中的网络消息协议，包括Unity客户端与各服务器之间的通信以及服务器之间的内部通信。通过分析Protocol Buffers定义文件，整理了完整的消息流程流转图，用于评估Java移植进度和理解系统通信逻辑。

## 服务器架构与通信关系

```
Unity客户端 ←→ GateServer ←→ CentralServer ←→ SceneServer
                         ↓           ↓         ↓
                     LoginServer ←→ BalanceServer
                         ↓
                     LogServer (日志收集)
                         ↓
                     RemoteConsole (管理控制台)
```

## 消息协议分析

### 1. Unity客户端与服务器通信协议

#### 1.1 客户端到服务器消息

**Unity客户端 → GateServer**

文件：`GCToCS.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 8193 | eMsgToGSToCSFromGC_AskLogin | 登录请求 | sdk, platform, name, passwd, ipaddress, equimentid |
| 8194 | eMsgToGSToCSFromGC_AskReconnectGame | 重连游戏请求 | name, passwd |
| 8195 | eMsgToGSToCSFromGC_AskComleteUserInfo | 完善用户信息 | nickname, headid, sex |
| 8196 | eMsgToGSToCSFromGC_AskUserGameInfo | 请求用户游戏信息 | 无 |
| 8197 | eMsgToGSToCSFromGC_UserAskGetCLReward | 请求领取签到奖励 | 无 |
| 8200 | eMsgToGSToCSFromGC_Notice | 发送公告 | type, notice |
| 8201 | eMsgToGSToCSFromGC_AskCurtNotice | 获取当前公告 | type |
| 8210 | eMsgToGSToCSFromGC_AskAddToSNSList | 添加好友/黑名单 | nickname, type |
| 8211 | eMsgToGSToCSFromGC_AskRemoveFromSNSList | 移除好友/黑名单 | guididx, type |
| 8212 | eMsgToGSToCSFromGC_AskSendMsgToUser | 发送消息给用户 | guididx, contents |
| 8213 | eMsgToGSToCSFromGC_AskInviteFriendsToBattle | 邀请好友对战 | battleid, guididx |
| 8214 | eMsgToGSToCSFromGC_AskQueryUserByNickName | 通过昵称查询用户 | nickname |
| 8215 | eMsgToGSToCSFromGC_GCReplyAddFriendRequst | 回复好友请求 | guididx, reply |
| 8216 | eMsgToGSToCSFromGC_GCReplyInviteToBattle | 回应战斗邀请 | nickname |
| 8217 | eMsgToGSToCSFromGC_AskAddToSNSListByID | 通过ID添加好友/黑名单 | userid, type |
| 8218 | eMsgToGSToCSFromGC_AskCanInviteFriends | 检查是否可以邀请好友 | 无 |
| 8220 | eMsgToGSToCSFromGC_BUYRunes | 购买符文 | typeid |
| 8221 | eMsgToGSToCSFromGC_EuipRunes | 装备符文 | runeid, topos |
| 8222 | eMsgToGSToCSFromGC_UnloadRunes | 卸下符文 | page, pos |
| 8223 | eMsgToGSToCSFromGC_ComposeRunes | 合成符文 | runesid[] |
| 8224 | eMsgToGSToCSFromGC_AskBuyGoods | 请求购买商品 | commondityid, consumetype, num |
| 8230 | eMsgToGSToCSFromGC_AskMailInfo | 请求邮件信息 | mailId |
| 8231 | eMsgToGSToCSFromGC_AskGetMailGift | 获取邮件礼物 | mailId |
| 8240 | eMsgToGSToCSFromGC_AskGuideBattle | 请求引导战斗 | mapid, ntype |
| 8241 | eMsgToGSToCSFromGC_AskGuideStepId | 请求引导步骤ID | type, step, state |
| 8242 | eMsgToGSToCSFromGC_CompCSGuideStepId | 完成CS引导步骤 | guidepart, bcomp |
| 8250 | eMsgToGSToCSFromGC_AskQuickBattle | 请求快速战斗 | mapid |
| 8251 | eMsgToGSToCSFromGC_AskStopQuickBattle | 停止快速战斗 | 无 |
| 8260 | eMsgToGSToCSFromGC_AskCreateRoom | 创建房间 | mapid, passwd |
| 8261 | eMsgToGSToCSFromGC_AskAddRoom | 加入房间 | battleid, passwd |
| 8262 | eMsgToGSToCSFromGC_AskLeaveRoom | 离开房间 | 无 |
| 8263 | eMsgToGSToCSFromGC_AskChangeRoomSeat | 更换房间座位 | newpos |
| 8264 | eMsgToGSToCSFromGC_AskReadyRoom | 房间准备 | 无 |
| 8265 | eMsgToGSToCSFromGC_AskCancelRoom | 取消房间 | 无 |
| 8266 | eMsgToGSToCSFromGC_AskStartRoom | 开始房间游戏 | 无 |
| 8267 | eMsgToGSToCSFromGC_AskChatInRoom | 房间聊天 | chat |
| 8268 | eMsgToGSToCSFromGC_AskReEnterRoom | 重新进入房间 | 无 |
| 8269 | eMsgToGSToCSFromGC_AskRoomList | 请求房间列表 | 无 |
| 8270 | eMsgToGSToCSFromGC_AskGoodscfg | 请求商品配置 | 无 |
| 8280 | eMsgToGSToCSFromGC_AskCreateMatchTeam | 创建匹配队伍 | matchtype, mapid |
| 8281 | eMsgToGSToCSFromGC_AskAddMatchTeam | 加入匹配队伍 | friendsNickName |
| 8282 | eMsgToGSToCSFromGC_AskRemoveMatchTeam | 移除匹配队伍 | 无 |
| 8283 | eMsgToGSToCSFromGC_AskInviteJoinMatchTeam | 邀请加入匹配队伍 | friendsNickName |
| 8284 | eMsgToGSToCSFromGC_AskStartMatch | 开始匹配 | 无 |
| 8285 | eMsgToGSToCSFromGC_AskStopMatch | 停止匹配 | 无 |
| 8286 | eMsgToGSToCSFromGC_AskChangeNickName | 更改昵称 | newnickname |
| 8287 | eMsgToGSToCSFromGC_RequestMatchTeamList | 请求匹配队伍列表 | 无 |
| 8288 | eMsgToGSToCSFromGC_NotifyOneMatchNeedOneRet | 通知单个匹配结果 | mapid, fightid, isAccept |
| 8290 | eMsgToGSToCSFromGC_AskOneTaskRewards | 请求任务奖励 | task_guid |
| 8500 | eMsgToGSToCSFromGC_AskChangeheaderId | 更改头像ID | newheaderid |
| 8501 | eMsgToGSToCSFromGC_GmCmd | GM命令 | gmcmd |
| 8502 | eMsgToGSToCSFromGC_AskBlackListOnlineInfo | 请求黑名单在线信息 | 无 |
| 8503 | eMsgToGSToCSFromGC_AskRecoinRune | 重铸符文 | rune_id, pay_type, cost |
| 8505 | eMsgToGSToCSFromGC_CDKReq | CDKey请求 | cdkstr |
| 8550 | eMsgToGSToCSFromGC_UIEvent | UI事件 | eventlist |

**Unity客户端 → LoginServer**

文件：`GCToLS.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 40961 | eMsgToLSFromGC_AskLogin | 登录认证 | platform, uin, sessionid |

#### 1.2 服务器到客户端消息

**GateServer → Unity客户端**

文件：`GSToGC.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 1 | eMsgToGCFromGS_GCAskPingRet | Ping响应 | 无 |
| 2 | eMsgToGCFromGS_NotifyUserBaseInfo | 通知用户基本信息 | 无 |
| 3 | eMsgToGCFromGS_NotifySystemAnnounce | 系统公告 | 无 |
| 4 | eMsgToGCFromGS_NotifyNetClash | 网络冲突 | 无 |
| 5 | eMsgToGCFromGS_GCAskRet | 通用响应 | 无 |
| 7 | eMsgToGCFromGS_NotifyHeroList | 通知英雄列表 | 无 |
| 8 | eMsgToGCFromGS_NotifyBattleBaseInfo | 通知战斗基本信息 | 无 |
| 9 | eMsgToGCFromGS_NotifyBattleSeatPosInfo | 通知战斗座位位置信息 | 无 |
| 10 | eMsgToGCFromGS_NotifyBattleStateChange | 通知战斗状态变化 | 无 |
| 11 | eMsgToGCFromGS_NotifyCurBattleChange | 通知当前战斗变化 | 无 |
| 12 | eMsgToGCFromGS_NotifyGameObjectAppear | 通知游戏对象出现 | 无 |
| 13 | eMsgToGCFromGS_NotifyGameObjectDisappear | 通知游戏对象消失 | 无 |
| 14 | eMsgToGCFromGS_NotifyGameObjectFreeState | 通知游戏对象自由状态 | 无 |
| 15 | eMsgToGCFromGS_NotifyGameObjectRunState | 通知游戏对象奔跑状态 | 无 |
| 16 | eMsgToGCFromGS_NotifyGameObjectPrepareSkillState | 通知游戏对象准备技能状态 | 无 |
| 17 | eMsgToGCFromGS_NotifyGameObjectReleaseSkillState | 通知游戏对象释放技能状态 | 无 |
| 18 | eMsgToGCFromGS_NotifyGameObjectDeadState | 通知游戏对象死亡状态 | 无 |
| 19 | eMsgToGCFromGS_NotifyGoodsInf | 通知物品信息 | 无 |
| 20 | eMsgToGCFromGS_NotifyBattleLoadingState | 通知战斗加载状态 | 无 |
| 21 | eMsgToGCFromGS_NotifyBattleHeroInfo | 通知战斗英雄信息 | 无 |
| 22 | eMsgToGCFromGS_BagRunesInfoChange | 背包符文信息变化 | 无 |
| 23 | eMsgToGCFromGS_ExchangeGold | 兑换金币 | 无 |
| 24 | eMsgToGCFromGS_ChatInRoom | 房间聊天 | 无 |
| 25 | eMsgToGCFromGS_NotifySkillHitTarget | 通知技能击中目标 | 无 |
| 26 | eMsgToGCFromGS_NotifyHPChange | 通知生命值变化 | 无 |
| 27 | eMsgToGCFromGS_NotifyMPChange | 通知魔法值变化 | 无 |
| 28 | eMsgToGCFromGS_NotifyTryToChooseHero | 通知尝试选择英雄 | 无 |
| 29 | eMsgToGCFromGS_NotifyChooseHeroTimeEnd | 通知选择英雄时间结束 | 无 |
| 30 | eMsgToGCFromGS_NotifySkillEntityInfo | 通知技能实体信息 | 无 |
| 31 | eMsgToGCFromGS_NotifyFightPropertyInfo | 通知战斗属性信息 | 无 |
| 34 | eMsgToGCFromGS_NotifyHPInfo | 通知生命值信息 | 无 |
| 35 | eMsgToGCFromGS_NotifyMPInfo | 通知魔法值信息 | 无 |
| 36 | eMsgToGCFromGS_NotifyHeroInfo | 通知英雄信息 | 无 |
| 37 | eMsgToGCFromGS_NotifyBuffInfo | 通知Buff信息 | 无 |
| 38 | eMsgToGCFromGS_NotifyBuffRemove | 通知Buff移除 | 无 |
| 39 | eMsgToGCFromGS_NotifySkillInfo | 通知技能信息 | 无 |
| 40 | eMsgToGCFromGS_NotifyBattleFinish | 通知战斗结束 | 无 |
| 41 | eMsgToGCFromGS_NotifyExpInfo | 通知经验信息 | 无 |
| 42 | eMsgToGCFromGS_NotifyHeroLevelInfo | 通知英雄等级信息 | 无 |
| 43 | eMsgToGCFromGS_NotifyAbsorbBegin | 通知吸收开始 | 无 |
| 44 | eMsgToGCFromGS_NotifyAbsorbMonsterResult | 通知吸收怪物结果 | 无 |
| 45 | eMsgToGCFromGS_NotifyCancelAbsorbSkill | 通知取消吸收技能 | 无 |
| 46 | eMsgToGCFromGS_NotifyUserGameInfo | 通知用户游戏信息 | 无 |
| 47 | eMsgToGCFromGS_NotifyHeroKills | 通知英雄击杀数 | 无 |
| 48 | eMsgToGCFromGS_NotifyCurDeadTimes | 通知当前死亡次数 | 无 |
| 49 | eMsgToGCFromGS_NotifyCurCP | 通知当前CP | 无 |
| 50 | eMsgToGCFromGS_NotifyCurAtkSpeed | 通知当前攻击速度 | 无 |
| 51 | eMsgToGCFromGS_NotifyFuryValue | 通知怒气值 | 无 |
| 52 | eMsgToGCFromGS_NotifyFuryState | 通知怒气状态 | 无 |
| 53 | eMsgToGCFromGS_NotifyHeroRebornTimes | 通知英雄重生次数 | 无 |
| 54 | eMsgToGCFromGS_NotifyBuyRebornSuccess | 通知购买重生成功 | 无 |
| 55 | eMsgToGCFromGS_BroadcastBattleHeroInfo | 广播战斗英雄信息 | 无 |
| 56 | eMsgToGCFromGS_NotifyPersonalCPChange | 通知个人CP变化 | 无 |
| 57 | eMsgToGCFromGS_BroadCurBattleResult | 广播当前战斗结果 | 无 |
| 58 | eMsgToGCFromGS_BroadBuildingDestroyByWho | 广播建筑被谁摧毁 | 无 |
| 59 | eMsgToGCFromGS_NotifyVoipRoomId | 通知语音房间ID | 无 |
| 60 | eMsgToGCFromGS_NotifyHeroDisplacementInfo | 通知英雄位移信息 | 无 |
| 61 | eMsgToGCFromGS_BroadcastPlayFinishVedio | 广播播放结束视频 | 无 |
| 62 | eMsgToGCFromGS_NotifyLeaveBattleSuccess | 通知离开战斗成功 | 无 |
| 63 | eMsgToGCFromGS_NotifyBornSolder | 通知召唤士兵 | 无 |
| 64 | eMsgToGCFromGS_NotifySkillEnd | 通知技能结束 | 无 |
| 65 | eMsgToGCFromGS_NotifyAltarBSIco | 通知祭坛BS图标 | 无 |
| 66 | eMsgToGCFromGS_WarningToSelectHero | 警告选择英雄 | 无 |
| 67 | eMsgToGCFromGS_NotifyGameObjectReleaseSkill | 通知游戏对象释放技能 | 无 |
| 68 | eMsgToGCFromGS_NotifyGameObjectSkillCD | 通知游戏对象技能冷却 | 无 |
| 69 | eMsgToGCFromGS_NotifySkillModelEmit | 通知技能模型发射 | 无 |
| 70 | eMsgToGCFromGS_NotifySkillModelEmitDestroy | 通知技能模型发射销毁 | 无 |
| 71 | eMsgToGCFromGS_NotifySkillModelHitTarget | 通知技能模型击中目标 | 无 |
| 72 | eMsgToGCFromGS_NotifySkillModelRange | 通知技能模型范围 | 无 |
| 73 | eMsgToGCFromGS_NotifySkillModelRangeEnd | 通知技能模型范围结束 | 无 |
| 74 | eMsgToGCFromGS_NotifySkillModelLeading | 通知技能模型引导 | 无 |
| 75 | eMsgToGCFromGS_NotifySkillModelSummonEffect | 通知技能模型召唤效果 | 无 |
| 76 | eMsgToGCFromGS_NotifySkillModelBufEffect | 通知技能模型Buff效果 | 无 |
| 77 | eMsgToGCFromGS_NotifySummonLifeTime | 通知召唤生命周期 | 无 |
| 78 | eMsgToGCFromGS_NotifySkillModelStartForceMove | 通知技能模型开始强制移动 | 无 |
| 79 | eMsgToGCFromGS_NotifySkillModelStartForceMoveStop | 通知技能模型开始强制移动停止 | 无 |
| 80 | eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport | 通知技能模型开始强制移动传送 | 无 |
| 81 | eMsgToGCFromGS_NotifyPassitiveSkillRelease | 通知被动技能释放 | 无 |
| 82 | eMsgToGCFromGS_NotifyPassitiveSkillLoad | 通知被动技能加载 | 无 |
| 83 | eMsgToGCFromGS_NotifyPassitiveSkillUnload | 通知被动技能卸载 | 无 |
| 84 | eMsgToGCFromGS_NotifySkillModelEmitTurn | 通知技能模型发射转向 | 无 |
| 85 | eMsgToGCFromGS_NotifyAFPData | 通知AFP数据 | 无 |
| 86 | eMsgToGCFromGS_NotifyBattleManagerChange | 通知战斗管理器变化 | 无 |
| 87 | eMsgToGCFromGS_NotifyBornObj | 通知出生对象 | 无 |
| 88 | eMsgToGCFromGS_NotifyReconnectInfo | 通知重连信息 | 无 |
| 89 | eMsgToGCFromGS_NotifyHeroGoodsInfo | 通知英雄物品信息 | 无 |
| 90 | eMsgToGCFromGS_NotifyOBReturnBattleRoom | 通知观察者返回战斗房间 | 无 |
| 91 | eMsgToGCFromGS_NotifyUserReturnBattleRoom | 通知用户返回战斗房间 | 无 |
| 92 | eMsgToGCFromGS_NotifyBattleAllUserInfo | 通知战斗所有用户信息 | 无 |
| 93 | eMsgToGCFromGS_NotifyUserBeAddedFirendInfo | 通知用户被添加好友信息 | 无 |
| 94 | eMsgToGCFromCS_NotifyDefaultHeros | 通知默认英雄 | 无 |
| 95 | eMsgToGCFromGS_NotifyOBAppear | 通知观察者出现 | 无 |
| 96 | eMsgToGCFromGS_NotifyKillNPC | 通知击杀NPC | 无 |
| 97 | eMsgToGCFromGS_NotifyAltarBSOk | 通知祭坛BS完成 | 无 |
| 98 | eMsgToGCFromGS_NotifySkillUpLv | 通知技能升级 | 无 |

**LoginServer → Unity客户端**

文件：`LSToGC.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 512 | eMsgToGCFromLS_NotifyLoginResult | 登录结果通知 | result |
| 513 | eMsgToGCFromLS_NotifyServerBSAddr | 服务器BS地址通知 | serverinfo[] |

### 2. 服务器间通信协议

#### 2.1 GateServer与CentralServer通信

**GateServer → CentralServer**

文件：`GSToCS.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 8193 | eMsgToCSFromGS_AskPing | Ping请求 | time |
| 8194 | eMsgToCSFromGS_AskRegiste | 注册请求 | gsid, ip, port, usepwd |
| 8195 | eMsgToCSFromGS_ReportGCMsg | 报告客户端消息 | nsid, othermsgid, othermsg |
| 8196 | eMsgToCSFromGS_ReportGetSomeMsg | 报告获取某些消息 | gotmsgid, otherval |
| 8197 | eMsgToCSFromGS_UserOffLine | 用户下线 | usernetid |

**CentralServer → GateServer**

文件：`CSToGS.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 24577 | eMsgToGSFromCS_AskPingRet | Ping响应 | time |
| 24578 | eMsgToGSFromCS_AskRegisteRet | 注册响应 | registe, curtime, ssbaseid, ssinfo[] |
| 24579 | eMsgToGSFromCS_OrderOpenListen | 命令开启监听 | 无 |
| 24580 | eMsgToGSFromCS_OrderCloseListen | 命令关闭监听 | 无 |
| 24581 | eMsgToGSFromCS_OrderPostToGC | 命令发送给客户端 | usernetinfo[], othermsgid, othermsg |
| 24582 | eMsgToGSFromCS_OrderKickoutGC | 命令踢出客户端 | gcnid |
| 24583 | eMsgToGSFromCS_OneSSConnected | 一个SS连接 | state, time, ssid, ip, port, netstate, basessid |
| 24584 | eMsgToGSFromCS_UserConnectedSS | 用户连接SS | ssid, gcnid[], battleid |
| 24585 | eMsgToGSFromCS_UserDisConnectedSS | 用户断开SS连接 | gcnid[] |

#### 2.2 CentralServer与SceneServer通信

**CentralServer → SceneServer**

文件：`CSToSS.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 16385 | eMsgToSSFromCS_AskPingRet | Ping响应 | time |
| 16386 | eMsgToSSFromCS_AskRegisteRet | 注册响应 | ret, time, basegsid, gsinfo[] |
| 16387 | eMsgToSSFromCS_NotifyUserInfo | 通知用户信息 | 无 |
| 16388 | eMsgToSSFromCS_OrderBeginNewBattle | 命令开始新战斗 | 无 |
| 16389 | eMsgToSSFromCS_NotifyBattleStateChange | 通知战斗状态变化 | 无 |
| 16390 | eMsgToSSFromCS_NotifyUsetNetInfoChange | 通知用户网络信息变化 | 无 |
| 16391-16420 | 配置通知消息 | 各种游戏配置通知 | 无 |
| 16426 | eMsgToSSFromCS_NotifySSGameSwitch | 通知SS游戏开关 | log_witch, gm_witch, solderwitch等 |
| 16427 | eMsgToSSFromCS_NotifyOBEnterBattle | 通知观察者进入战斗 | 无 |
| 16428 | eMsgToSSFromCS_NotifyUserReconnect | 通知用户重连 | 无 |
| 16429 | eMsgToSSFromCS_NotifyOBUser | 通知观察者用户 | 无 |
| 16430 | eMsgToSSFromCS_NotifyUserReconnectGame | 通知用户重连游戏 | 无 |
| 16431 | eMsgToSSFromCS_NotifyUserOffline | 通知用户下线 | 无 |
| 16432 | eMsgToSSFromCS_ReportSSMsg | 报告SS消息 | battleid, othermsg |
| 16433 | eMsgToSSFromCS_BattleKickOneUser | 战斗踢出一个用户 | 无 |
| 16434 | eMsgToSSFromCS_NotifySSGuideBattleEnd | 通知SS引导战斗结束 | battleid, guid |
| 16436 | eMsgToSSFromCS_NotifyUserInfoChange | 通知用户信息变化 | 无 |
| 16500 | eMsgToSSFromCS_CreateBattle | 创建战斗 | 无 |
| 16501 | eMsgToSSFromCS_OneUserOnline | 一个用户上线 | 无 |
| 16502 | eMsgToSSFromCS_OneUserOffline | 一个用户下线 | 无 |
| 16510 | eMsgToSSFromCS_FinishBattleResponse | 完成战斗响应 | 无 |

**SceneServer → CentralServer**

文件：`SSToCS.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 8193 | eMsgToCSFromSS_AskPing | Ping请求 | time |
| 8194 | eMsgToCSFromSS_AskRegiste | 注册请求 | 无 |
| 8195 | eMsgToCSFromSS_ReportBattleFinished | 报告战斗结束 | 无 |
| 8196 | eMsgToCSFromSS_ReportUserOffline | 报告用户下线 | 无 |
| 8197 | eMsgToCSFromSS_AskBuffCfgList | 请求Buff配置列表 | 无 |
| 8198 | eMsgToCSFromSS_AskSkillCfgList | 请求技能配置列表 | 无 |
| 8199 | eMsgToCSFromSS_AskAllCfgList | 请求所有配置列表 | 无 |
| 8200 | eMsgToCSFromSS_AskHeroCfgList | 请求英雄配置列表 | 无 |
| 8201 | eMsgToCSFromSS_AskShopfgList | 请求商店配置列表 | 无 |
| 8202 | eMsgToCSFromSS_AskGoodsfgList | 请求商品配置列表 | 无 |
| 8203 | eMsgToCSFromSS_AskPublicLuaStr | 请求公共Lua字符串 | 无 |
| 8204 | eMsgToCSFromSS_AskMapCfgList | 请求地图配置列表 | 无 |
| 8205 | eMsgToCSFromSS_AskMapCfgData | 请求地图配置数据 | 无 |
| 8206 | eMsgToCSFromSS_AskUpdateData | 请求更新数据 | 无 |
| 8207 | eMsgToCSFromSS_AskAddGold | 请求添加金币 | 无 |
| 8210 | eMsgToCSFromSS_AskChangeFirstWinTime | 请求更改首次胜利时间 | guid, curtime |
| 8211-8224 | 配置请求消息 | 各种游戏配置请求 | 无 |
| 8225 | eMsgToCSFromSS_AskUpdateGuideStep | 请求更新引导步骤 | 无 |
| 8226 | eMsgToCSFromSS_AskUserGoHall | 请求用户返回大厅 | 无 |
| 8227 | eMsgToCSFromSS_ReportBattleShowResult | 报告战斗显示结果 | battleid, result |
| 8228 | eMsgToCSFromSS_ReportGotSomeMsg | 报告获取某些消息 | gotmsgid, otherval |
| 8229 | eMsgToCSFromSS_AllBattleInfo | 所有战斗信息 | 无 |
| 8230 | eMsgToCSFromSS_BattleLog | 战斗日志 | guid, log_type, log_str |
| 8231 | eMsgToCSFromSS_UpdateGuideBattleStep | 更新引导战斗步骤 | guid, taskid, num |
| 8232 | eMsgToCSFromSS_AskSSGameLogSwitch | 请求SS游戏日志开关 | 无 |
| 8300 | eMsgToCSFromSS_CreateBattleResponse | 创建战斗响应 | 无 |
| 8310 | eMsgToCSFromSS_FinishBattle | 完成战斗 | 无 |

#### 2.3 CentralServer与BalanceServer通信

目前没有找到明确的CentralServer与BalanceServer之间的Protocol Buffers定义文件，但从系统架构来看，BalanceServer负责负载均衡，可能通过以下方式进行通信：

1. 服务器状态同步
2. 负载信息共享
3. 用户分配策略协调

#### 2.4 服务器与LogServer通信

文件：`ToLog.proto`

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 未知 | eMsgToLog_WriteLog | 写入日志 | log_str |

各服务器通过LogServer统一收集和管理日志信息，便于系统监控和问题排查。

#### 2.5 CentralServer与RemoteConsole通信

文件：`CSToRC.proto` 和 `RCToCS.proto`

**CentralServer → RemoteConsole**

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 未知 | 服务器状态通知 | 通知服务器状态信息 | 无 |

**RemoteConsole → CentralServer**

| 消息ID | 消息名称 | 功能描述 | 参数 |
|--------|----------|----------|------|
| 未知 | 管理命令 | 发送管理命令 | 无 |

RemoteConsole提供远程管理功能，允许运维人员通过GUI界面监控和管理服务器。

## 消息流程图

### 1. 用户登录流程

```
Unity客户端 -> LoginServer: eMsgToLSFromGC_AskLogin(登录认证)
LoginServer -> Unity客户端: eMsgToGCFromLS_NotifyLoginResult(登录结果)
LoginServer -> Unity客户端: eMsgToGCFromLS_NotifyServerBSAddr(服务器地址)
Unity客户端 -> GateServer: 连接
GateServer -> CentralServer: eMsgToCSFromGS_AskRegiste(注册)
CentralServer -> GateServer: eMsgToGSFromCS_AskRegisteRet(注册响应)
Unity客户端 -> GateServer: eMsgToGSToCSFromGC_AskLogin(游戏登录)
GateServer -> CentralServer: eMsgToCSFromGS_ReportGCMsg(报告消息)
```

### 2. 战斗匹配流程

```
Unity客户端 -> GateServer: eMsgToGSToCSFromGC_AskQuickBattle(请求快速战斗)
GateServer -> CentralServer: eMsgToCSFromGS_ReportGCMsg(报告消息)
CentralServer -> SceneServer: eMsgToSSFromCS_OrderBeginNewBattle(命令开始新战斗)
SceneServer -> CentralServer: eMsgToCSFromSS_ReportBattleFinished(报告战斗结束)
CentralServer -> GateServer: eMsgToGSFromCS_OrderPostToGC(命令发送给客户端)
GateServer -> Unity客户端: GSToGC战斗相关消息(通知战斗信息)
```

### 3. 实时战斗流程

```
Unity客户端 -> GateServer: 战斗操作消息
GateServer -> CentralServer: eMsgToCSFromGS_ReportGCMsg(报告消息)
CentralServer -> SceneServer: eMsgToSSFromCS_NotifyBattleStateChange(通知战斗状态变化)
SceneServer -> CentralServer: 战斗状态更新
CentralServer -> GateServer: eMsgToGSFromCS_OrderPostToGC(命令发送给客户端)
GateServer -> Unity客户端: GSToGC战斗状态消息(通知战斗状态)
```

## Java移植进度评估

基于消息协议分析，可以评估Java移植进度：

### 1. 客户端与服务器通信协议 (100%消息)

- **已实现**: Unity客户端与GateServer之间的通信基础框架
- **待实现**: 完整的消息处理器，约100条消息

### 2. GateServer与CentralServer通信协议 (7条消息)

- **已实现**: 基础网络通信框架
- **待实现**: 完整的消息处理器，约7条消息

### 3. CentralServer与SceneServer通信协议 (约50条消息)

- **已实现**: 基础网络通信框架
- **待实现**: 完整的消息处理器和配置管理，约50条消息

### 4. 其他服务器间通信协议

- **已实现**: 基础网络通信框架
- **待实现**: 各服务器间的完整消息处理器

### 总体进度评估

- **架构框架**: 已完成约70%
- **消息协议实现**: 已完成约20%
- **功能模块**: 已完成约30%

通过分析消息协议，可以明确下一步移植工作的优先级和具体任务，确保Java版本的系统与原C++系统功能完全一致。