# Design（排查笔记）

## 用户现象与范围

用户选择本轮只修块 A（CP + 战绩）：`1- 我的CP值初始还是有9万多`、
`3- 我的英雄被杀、击杀别人后，我的击杀、被击杀等数值都没有更新变化`。
#2 泉水回血、#4 箭塔留后续批次。

## 决定性实证（2026-12-06 21:13 用户局 `battleId=1`）

- `gate-server.log` 21:1x 精确统计：`49`(CurCP) 2 次、`235` 1 次、`129` 1 次（+15s 解锁），
  但 **`55`(BroadcastBattleHeroInfo) / `47`(NotifyHeroKills) / `48`(NotifyCurDeadTimes) /
  `96`(NotifyKillNPC) / `131` / `56` 全为 0**。
- 临时在 `OrderPostToGCFromSSHandler` 打印 `CurCP` payload（已还原）：
  `hex=083110711880b5182000` → `msgid=49, targetguid=113, person_cp=400000, team_cp=0`
  （varint `80 b5 18` = 400000）。**服务端 CP 值完全正确**，客户端 `person_cp/1000=400`。
- 客户端 `output_log.txt` 21:16 已无 `can not find the resource` / `Handle Error msgid: 12`
  （`IfNotNeedSynSight` 修复生效），`Set local player guid!1` 正常。

## 根因：CP 与战绩同源于 `BroadcastBattleHeroInfo`(55)

- 客户端 `GamePlayWindow.SetCp()`（`GamePlayWindow.cs:380-390`）用
  `CPLabel.text = CpDic[player.GameObjGUID].Cp.ToString()`，
  `CpDic = BattleingData.Instance.GetCamp(player.EntityCamp)`。
- `BattleingData.AddPlayer(targetID, temp, BattleDataType.Cp)`（`BattleingData.cs:85-105`）
  开头 `GetCamp(sGUID)` 在 `AllRedHeroBattle`/`AllBlueHeroBattle` 都无该 key 时返回 null 并 **return**，
  即 `AddPlayer` 不会创建条目。
- 英雄条目由 `OnNetMsg_BroadcastBattleHeroInfo`
  （`CGLCtrl_GameLogic_MsgHandler.cs:2233-2253`）里的
  `BattleingData.Instance.AddInitPlayer(sGUID, nickName, heroKills, deadTimes, ...)` 建立，
  同时 `UIGameBattleInfo.SetInfoInit(...)` 初始化战绩 UI。
- `BroadcastBattleHeroInfo.HeroInfo` 含 `kills` / `deadtimes` / `assist` / `level` 等
  （`common/src/main/proto/GSToGC.proto:566-592`），客户端 `AddInitPlayer` 写入
  `HeroBattleInfo.Kills/Deaths/Assist/Level`。
- ⇒ Java 缺 55 开局广播 ⇒ `CpDic` 为空 ⇒ `CPLabel` 保留 UI prefab 初始文本（9 万多），
  且击杀/死亡 UI 无数据；47/48 不下发 ⇒ 数值变化也不更新。

## C++ 语义（只读绝对路径）

- `SSBattle.cpp:413-420`：英雄初始化循环之后，对每个 `piUser != NULL` 的座位
  `PostMsgToGC_BattleHeroInfo(piUser)`；`SSBattle.cpp:940` 重连时再发一次。
- `SSBattle_MsgPoster.cpp:54-88` `PostMsgToGC_BattleHeroInfo` 组包：
  遍历 `m_asBattleUserInfo` 的 `pcHero`，`set_guid/masterguid/nickname/level/campid/
  kills/deadtimes/hp/mp/heroid/headid/assist`，`BroadMsgToGC`（或 OB 时 `SendMsgToOB`）。
- `SSGameUnit.cpp:530-543` `NotifyKillHeroMsgToGC`：`AddSSendData_HeroKills()` 后
  `BroadMsgToGC(GSToGC::HeroKills)`，`guid=killerGUID`、`kills=un32HeroKills`（消息 47）。
- `SSHero.cpp:1982-1994`：死亡时 `BroadMsgToGC(GSToGC::CurDeadTimes)`，
  `objguid/deadtimes/killer_camp/ifAced/camp/reasonheroguid/herostate/herotitle`（消息 48）。
- `SSHero.cpp:1800-1807` `AddKillNPC`：`NotifyKillNPC`(96) 走 `SendMsgToSelfAndOB`；
  Java 已有 `BattleNotifyService.notifyKillNPCChanged`，本轮不动。

## Java 侧现状

- `BattleReconnectSnapshotService.broadcastBattleHeroInfoSnapshot()`
  （`:190-241`）**已实现 55 组包**，用 `playerRuntimeService.getPlayerRegistry().
  getPlayerToHeroObjGuidMap()` + `playerBattleStatsProvider`，出站
  `outboundGateway.getBattleOutboundInternal().broadcast(battleId, ...)`；
  但只在 `BattleCommandAccessImpl.java:76`（重连路径）调用。
- `BattleNotifyService` 无 `notifyHeroKills` / `notifyCurDeadTimes` 方法；
  `outbound.sendMsgToAllWatcher(Message,int)` → `BattleNotifyGatewayImpl:93` →
  `SightSystem.sendMsgToAllWatcher:1183-1190` → `getBattleOutboundInternal().
  broadcast(identity.getBattleId(), ...)`，即 C++ `BroadMsgToGC` 等价，无需额外 battleId 参数。
- 死亡/击杀链在 `UnitBroadcastListener`：
  - `onDead(unit, killer)` (`:59-75`)：`syncPlayerDeath` → `owner.recordDeath(playerStats)`；
    英雄分支另有 `notifyHeroRebornTimes`。**无 48**。
  - `onKillAchieved(attacker, victim)` (`:96-99`) → `syncPlayerKill` (`:185-204`)：
    `victim instanceof Hero` 时 `owner.recordKill(playerStats)` 后直接 return。**无 47**。
  - `BattleUnitEventBridgeService.recordKill` (`:75-77`) 只 `stats.setKills(+1)`；
    `recordDeath` 同理只改 stats。
  - `owner.notifyService` 是 `BattleNotifyService`（`BattleUnitEventBridgeService` 字段，
    由 `BattleAssembler` 装配）。

## 实施设计

1. `BattleService.bootstrapBattleWorldIfNeeded` 收尾（紧邻
   `sendInitialBattleDelayTimeToAll()`）调用
   `session.getReconnectSnapshotService().broadcastBattleHeroInfoSnapshot()`，
   对齐 C++ `SSBattle.cpp:413-420` 开局广播；此时 `bindPlayerHeroObjGuid` 已完成，
   6 个英雄条目齐备。
2. `BattleNotifyService` 新增 `notifyHeroKills(long killerHeroObjGuid, int kills)` 与
   `notifyCurDeadTimes(long deadHeroObjGuid, int deadTimes, int killerCamp, int camp,
   long reasonHeroObjGuid)`，组 47/48 后 `outbound.sendMsgToAllWatcher(msg, msgId)`。
3. `UnitBroadcastListener.syncPlayerKill` 在 `owner.recordKill(playerStats)` 后调用
   `owner.notifyService.notifyHeroKills(attacker.getObjectId(), playerStats.getKills())`；
   `onDead` 的英雄分支调用 `owner.notifyService.notifyCurDeadTimes(...)`，
   `deadTimes` 取 `playerStats.getDeaths()`（经 `resolvePlayerBattleStats(unit)`）。
4. 定向测试：开局 55 广播接线（源码锁 + 行为）、47/48 组包与链路；
   **真红验证**后跑门禁与运行实证（gate 日志 SHALL 出现 55/47/48）。

## 实施与验证（2026-12-06 收尾）

- 1.1 `BattleService.bootstrapBattleWorldIfNeeded` 在 `sendInitialBattleDelayTimeToAll()` 之后调用
  `broadcastBattleHeroInfoSnapshot()`，复用既有 55 组包，未改 `BattleSession`。
- 1.2 `BattleNotifyService` 新增 `notifyHeroKills` / `notifyCurDeadTimes`，走
  `outbound.sendMsgToAllWatcher(msg, msgId)`（`BattleNotifyGatewayImpl:93` → `SightSystem:1183-1190` →
  `getBattleOutboundInternal().broadcast`），等价 C++ `BroadMsgToGC`，无额外 battleId 参数。
- 1.3 `UnitBroadcastListener.onDead` 英雄分支 `notifyHeroDeadTimes(unit, killer)` 下发 48；
  `syncPlayerKill` 在 `recordKill` 后下发 47；`killerHeroObjGuid` 经 `resolveAssistHeroObjGuid`
  归到父英雄，对齐 C++ `pReasonHero`（`SSHero.cpp:1940-1957`）。
- `ifAced` / `herostate` / `herotitle` 属连杀与团灭状态机制（`CheckIfAced` / `HeroKillState`），
  本轮不下发、proto2 可选字段保持缺省；属后续批次，SHALL NOT 记为已对齐。
- 定向测试 `BattleHeroInfoBroadcastTest`（4 例）+ `BattleUnitEventBridgeServiceTest` 补 2 个 verify；
  真红 5 例 FAILURES 后恢复重绿（10 例 0 失败）。
- 全量 `mvn test` 1788 例 0 失败；`python scripts/ci/check_all.py` 12 步全绿
  （hotswap-shape scanned=1296 violations=0、java-size allowlist=2 stale=0、docs violations=0）；
  `openspec validate --changes --specs` 164 passed 0 failed。
- 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle battleId=89200`
  （gate `session=1026`）：22:10:59.275 `Forwarded message 55`，紧邻 49/235/129；
  22:10:15~22:11:28 共 5 次 `Forwarded message 48`、22:11:28.522 `Forwarded message 47`
  （紧随一次 48）。另一次 `battleId=89100` 的 55 到达 Gate 时假客户端已失活，
  仅记 `Client 1007 not found or disconnected`。
