## Why

客户端点击「人机对战」后：发出 8280(`AskCreateMatchTeam`) → GateServer 转发 → CentralServer **成功创建**队伍（日志 `User 1 (nsid 1001) created match team, matchType=2, mapId=1001`）→ 但客户端**毫无 UI 反应**，也**不再发 8284**(`AskStartMatch`)。

根因是 Java 侧漏了两条通知。C++ 原件 `cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchTeam.cpp:38-76` 的 `CCSMatchTeam::AddOneUser()` 在创建队伍后下发：

```cpp
GSToGC::NotifyMatchTeamBaseInfo msgBaseInfo;          // 222
msgBaseInfo.set_teamid(mTeamId);
msgBaseInfo.set_matchtype(mMatchType);
msgBaseInfo.set_mapid(mMapId);
pPlayer->m_pUser->PostMsgToGC(msgBaseInfo, msgBaseInfo.msgid());
GSToGC::NotifyMatchTeamPlayerInfo msgMyInfo;          // 223
msgMyInfo.set_postion(mVPlayer.size());
msgMyInfo.set_nickname(...); msgMyInfo.set_headid(...);
msgMyInfo.set_userlevel(...); msgMyInfo.set_isinsert(true);
pPlayer->m_pUser->PostMsgToGC(msgMyInfo, msgMyInfo.msgid());
```

这是客户端初始化队伍界面（`TeamMatchCtrl.InitTeamBaseInfo` → `Enter()` → 广播 `eGameEvent_TeamMatchEnter` → `TeamMatchWindow.Show()`）的**唯一输入**。

而 Java `MatchmakingService.handleCreateMatchTeam`(`:128-131`) 成功路径只有打日志 + `sendAskRet(gateCtx, nsid, 8280, 0)`——**从未下发 222/223**。核实：proto 有定义（`GSToGC.proto:149-151`、字段 `:361-377`）、客户端 protobuf 类存在（`Assets/ProtobuMsg/GSToGC.cs`），但 Java 全仓库 grep `NotifyMatchTeam` **零命中**。

次因：C++ `OnMsgFromGC_AskCreateMatchTeam`(`CSBattleMgr.cpp:441-452`) 成功时 `return eNormal`，**不发 AskRet**；只有失败分支（如 `AskAddMatchTeam` 失败）才 `PostMsgToGC_AskRetMsg`。Java 在成功路径也发 `sendAskRet(8280, 0)`，属偏离原件的多余回包。实测该多余回包与异常现象一一对应：4 秒内客户端发 **43 次** 8280、服务器回 **43 次** AskRet。

前置已就绪：`gs-reply-gc-ping-locally` 修好了大厅掉线（gate 日志每秒 `Replied PingRet`，session 不再重连），`remove-ss-direct-movedir-handler` 打通了 Gate→Scene 转发（16387 只注册一次）。现在才第一次真正走到「点击按钮 → 服务器处理 → 等回包」这一步。

## What Changes

- 创建队伍成功后，向该玩家下发 `NotifyMatchTeamBaseInfo`(222)：`teamid` / `matchtype` / `mapid`（对齐 `CMatchTeam.cpp:50-53`）。
- 随后下发 `NotifyMatchTeamPlayerInfo`(223)：`postion=0`、`nickname` / `headid` / `userlevel` 取自玩家数据、`isinsert=true`（对齐 `:55-59`，单人创建时 `mVPlayer.size()==0`）。
- 抽通用 `sendToClient(gateCtx, nsid, msgId, payload)`，与现有 `sendAskRet` 共用 `CSToGS.OrderPostToGC`(24581) 通道。
- 引入 `teamId`：当前 `MatchmakingService` 无队伍概念（只有 `waitingPlayers` / `nsidToPlayerMap`），需新增自增 id 来源。
- **移除成功路径的** `sendAskRet(8280, 0)`；AskRet 仅在失败分支下发（无绑定 userId → 3，用户不存在 → 4）。

## Capabilities

### New Capabilities

- `match-team-info-notify`: CentralServer 创建匹配队伍后下发 `NotifyMatchTeamBaseInfo`(222) / `NotifyMatchTeamPlayerInfo`(223) 的时机与字段语义，以及 `GSToGC.AskRet`(5) 仅在失败路径下发的约定。

### Modified Capabilities

（无。现有 `openspec/specs/` 下均为 sight / 广播 / 登录相关 capability，不涉及匹配队伍通知。）

## Impact

- `central-server/src/main/java/.../centralserver/service/MatchmakingService.java`（预期唯一改动文件）。
- 行为影响：客户端首次收到 222/223；创建成功路径不再收到 AskRet(5)。
- proto 无改动；客户端代码无改动。
- **验证风险**（必须知悉）：客户端是否真能据此显示 UI，**无法从当前 `unity_lastwar/Assets/Scripts` 源码确认**——该目录下搜不到任何 222/223/`AskRet`(5) 的处理代码，`TeamMatchCtrl.Enter()` / `InitTeamBaseInfo()` 也无调用者。而实际运行的 exe 编译于 2016-05-25，与现有源码很可能不同步。因此本 change 的效果**只能靠实跑验证**。
- 不在本 change 范围：8284 之后的匹配推进与开局链路、`matchType=2` 是否应为 `EBMT_Ai`(`=1`) 的核对、`NotifyMatchTeamSwitch`(224)。
