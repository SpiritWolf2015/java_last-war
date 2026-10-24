## Context

C++ `CCSBattle::Start()`（`cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:91-130`）：

```cpp
GSToGC::BattleSeatPosInfo sBattleSeatPosInfoMsg;   // 非房间进入，补充房间消息
if (m_Type != eBattleType_Room) {
    for (auto it = m_UserMap.begin(); ...) {       // 真人
        pPosInfo->set_pos(it->first);              // 座位
        pPosInfo->set_ifmaster(false);
        pPosInfo->set_ifready(true);
        pPosInfo->set_guid(pUser->GetGUID());
        pPosInfo->set_nickname(pUser->GetNickName());
        pPosInfo->set_headid(pUser->GetHeadID());
        pPosInfo->set_gold(pUser->GetGold());
    }
    for (auto it = m_AIRobots.begin(); ...) {      // AI 补位
        pPosInfo->set_pos(aiRobot.seat);
        ... set_guid(aiRobot.guid) / set_nickname(aiRobot.nickname)
        / set_headid(aiRobot.headid) / set_gold(0);
    }
}
for (auto it = m_UserMap.begin(); ...) {
    ...
    if (m_Type != eBattleType_Room) pUser->PostMsgToGC(sBattleSeatPosInfoMsg, sBattleSeatPosInfoMsg.msgid());
    // 之后才把 CreateBattle 发给 SceneServer
}
```

房间类型（eBattleType_Room）走的是另一条路径 `CCSBattleRoom::BroadcastMsg_BattleSeatPosInfo`
（`CSBattleRoom.cpp:247-296`）：单人进出房间时增量广播，`guid=0` 表示清空该座位。
Java 侧目前只有 `eBattleType_Match`（`MatchmakingService.sendCreateBattleToScene`），
房间路径尚未移植，因此本变更只覆盖非房间的匹配路径。

客户端依赖：`OnNetMsg_NotifyBattleSeatPosInfo` 按 `posinfo.guid` 建 `Iplayer` 并
`AccountDic.Add`；`guid==0` 时 `RemoveAccountBySeat(pos)`；`IsLocalPlayer(sGUID)` 命中时
赋值 `PlayerManager.LocalAccount` —— 这是选英雄界面 `HeroWindow.UpdateSureBtn()` 的前置条件。

## Goals / Non-Goals

**Goals：**

- 建战成功后给每个真人玩家下发 `BattleSeatPosInfo`(9)，使客户端 `LocalAccount` 非空。
- 座位号、guid、昵称与下发到 SceneServer 的 `CreateBattle` 完全一致（否则客户端座位显示与服务端错位）。
- 字段语义逐条对齐 C++（pos/guid/nickname/headid/gold、ifmaster=false、ifready=true、AI gold=0）。

**Non-Goals：**

- 不移植房间类型（`CCSBattleRoom::BroadcastMsg_BattleSeatPosInfo`）及其增量广播 / `guid=0` 清座位语义。
- 不改 `BattleBaseInfo`(8)、`NotifyHeroList`(7)、`BattleStateChange`(10) 的既有内容。
- 不动客户端（Unity 只读参考）。

## Decisions

**决策 1：座位号复用 `sendCreateBattleToScene` 的分配顺序，不另起一套编号。**

理由：客户端用 `pos` 索引座位（`mSpriteDic[pos-1]`），SceneServer 用 `seat` 作为战斗内身份，
两者必须一致；C++ 里二者同源于 `m_UserMap` 的 key。Java 的 `sendCreateBattleToScene` 以
`seat = 1..N` 给真人、`aiRobots` 的 key 给 AI，本变更沿用同一顺序。

**决策 2：构造与发送分离（`buildBattleSeatPosInfo` + `sendBattleSeatPosInfo`）。**

理由：构造部分是纯函数，可直接单测（座位内容对齐 C++）；发送部分只是
`OrderPostToGC` 包装 + `NetUtils.sendMsg`，与 `sendBattleBaseInfo` 同构，无需测。
也便于将来房间路径复用同一构造函数。

**决策 3：`headid` / `gold` 补进 `PlayerQueueInfo`。**

理由：C++ 从 `CCSUser` 取 `GetHeadID()` / `GetGold()`。Java 的参战列表目前只带 id/昵称/等级/阵营，
缺这两个字段；`CsMatchPlayer` 已有 `headId`（源自 `User.getHeadId()`），`gold` 需要从
`UserStatusService.getUserInfoObject(userId)` 取（取不到时为 0，不因此阻断建战）。

**决策 4：AI 的 headid 取 0，gold 取 0。**

理由：C++ 的 AI headid 来自头像配置表随机（`headMap`），Java 侧没有等价的头像表加载；
既有 `MatchTeam.buildPlayerInfo` 对 AI/队友也用 `headid=0`，保持一致。gold 与 C++ 一致取 0。

## Risks / Trade-offs

- **风险**：`BattleSeatPosInfo` 到达晚于选英雄界面打开，用户抢先点击仍会命中 null。
  **缓解**：C++ 的顺序是先发座位信息、再向 SceneServer 发 `CreateBattle`；本变更在同一处
  （`createBattle` 成功路径）先构造、与 `BattleBaseInfo` 一起下发，客户端还要再经过
  `AskEnterBattle` → `BattleStateChange` 才进选英雄界面，时间上留有余量。
- **风险**：`guid` 与客户端本地判断 `IsLocalPlayer` 不一致会仍然导致 LocalAccount 为空。
  **缓解**：`guid` 直接取 `player.getPlayerId()`，与 `CreateBattle` 下发的 `guid` 同源。

## Migration / Rollback

无数据迁移。回滚即删除 `sendBattleSeatPosInfo` 调用（会重新出现选英雄点击报错）。
