---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-06
---

# 02 - Battle主循环：开局英雄信息广播与击杀死亡战绩同步

> 本文沉淀 openspec change `fix-battle-hero-info-broadcast`（已实施、已归档）的 C++ 语义与 Java 落点。
> C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号 2026-12-06 经 ss 专用检索脚本
> `search_scene_server.py` 实测（SCANNED FILES 347 / 199，非空）并逐段 Read 复核。
> 检索排除 `CommonCPlus/` 与 `ThirdFunc/`；协议契约单独引用
> `java_last-war/common/src/main/proto/GSToGC.proto`。

## 背景与范围

用户实测两个现象：进战斗后「CP 初值仍 9 万多、与 C++ 不一致」，以及「英雄被杀/击杀别人后，
击杀、被击杀数值都不更新」。用户经范围选择本轮只修这两项（块 A），泉水回血与我方箭塔实例化留后续批次。

决定性实证（2026-12-06 21:13 用户局 `battleId=1`）：gate 日志 `49`(CurCP) 2 次、`235` 1 次、`129` 1 次，
但 `55`(BroadcastBattleHeroInfo)/`47`(NotifyHeroKills)/`48`(NotifyCurDeadTimes) 全为 0；
临时抓包 `CurCP` payload `083110711880b5182000` 解码 `msgid=49, targetguid=113,
person_cp=400000, team_cp=0`（客户端 `/1000` 显示 400），证明**服务端 CP 值正确**。
客户端 `GamePlayWindow.SetCp()` 取 `BattleingData.Instance.GetCamp(...)[player.GameObjGUID].Cp`，
而 `BattleingData.AddPlayer` 在 `CpDic` 无 key 时直接 return，英雄条目只能由
`OnNetMsg_BroadcastBattleHeroInfo` → `AddInitPlayer` 建立 ⇒ 根因是 Java 缺开局 55 广播，
且缺 47/48 实时战绩消息。

本文聚焦「开局 55 广播 → 客户端条目建立与 CP 消费 → 击杀 47 / 死亡 48 实时战绩」这一条窄链；
不覆盖重连快照的分层顺序（见 `details/02-Battle主循环-重连世界快照与AOI恢复细节.md`）、
击杀归因时间窗与助攻主干（见 `details/03-伤害结算-击杀与助攻归因链.md`）、
四条开局同步（见 `details/02-Battle主循环-英雄初始CP与开局四条同步.md`）、
`CurCP` 的广播分层 helper（见 `details/07-视野与广播系统-广播分层与消息路由.md`）。

## 结论摘要

1. C++ 三条语义源与消息 ID：开局 `SSBattle.cpp:413-420` 英雄初始化循环后逐座位
   `PostMsgToGC_BattleHeroInfo(piUser)`，组包在 `SSBattle_MsgPoster.cpp:54-88`
   （`BroadcastBattleHeroInfo` = **55**）；击杀 `SSGameUnit.cpp:530-543`
   `NotifyKillHeroMsgToGC` 组 `GSToGC::HeroKills`（**47**）；死亡 `SSHero.cpp:1982-1994`
   组 `GSToGC::CurDeadTimes`（**48**）。三者都走 `BroadMsgToGC`（55 在 OB 分支走 `SendMsgToOB`）。
2. `SSBattle.cpp:940` 重连路径再发一次 `PostMsgToGC_BattleHeroInfo(piUser)`，说明 55 同时服务开局/重连；
   Java 侧 `BattleReconnectSnapshotService.broadcastBattleHeroInfoSnapshot()` 早已实现 55 组包，
   但此前只由 `BattleCommandAccessImpl.java:76` 的重连路径调用，本轮只补上开局调用点。
3. 客户端 `BattleingData.AddPlayer`（`BattleingData.cs:85-105`）开头 `GetCamp(sGUID)` 在
   `AllBlueHeroBattle` / `AllRedHeroBattle` 都无 key 时返回 null 并 return，**不会创建条目**；
   条目唯一建立口是 `OnNetMsg_BroadcastBattleHeroInfo`（`CGLCtrl_GameLogic_MsgHandler.cs:2233-2253`）
   里的 `AddInitPlayer`（`BattleingData.cs:147`），同时初始化 `UIGameBattleInfo.SetInfoInit` 战绩 UI。
   缺 55 ⇒ `CpDic` 空 ⇒ `CPLabel` 保留 UI prefab 初始文本（用户所见「9 万多」）、战绩 UI 无数据。
4. 47/48 的消费口径：`OnNetMsg_NotifyHeroKills`（`CGLCtrl_GameLogic_MsgHandler.cs:2484-2511`）
   `AddPlayer(sguid, kills, BattleDataType.Kills)` + `UIGameBattleInfo`/`UIViewerBattleInfo.SetKillInfo`
   + `eGameEvent_NotifyChangeKills`；`OnNetMsg_NotifyCurDeadTimes`（`:2516-2538`）
   `AddPlayer(targetID, deadtimes, BattleDataType.Deaths)` + `MsgInfoManager.SetKillDeathPlayer`
   + 两个 EventCenter 广播。二者都以 `AddPlayer` 写入，故**依赖 55 先建立条目**。
5. Java 落点：`BattleService.bootstrapBattleWorldIfNeeded` 收尾调用
   `broadcastBattleHeroInfoSnapshot()`；`BattleNotifyService` 新增 `notifyHeroKills` /
   `notifyCurDeadTimes`，经 `outbound.sendMsgToAllWatcher(msg, msgId)` 对齐 `BroadMsgToGC`；
   `UnitBroadcastListener.onDead` 英雄分支与 `syncPlayerKill` 分别接入 48 / 47。
6. `ifAced` / `herostate` / `herotitle` 属连杀与团灭状态机制（`CheckIfAced` / `HeroKillState`），
   本轮不下发、proto2 可选字段保持缺省，SHALL NOT 记为已对齐（见文末【待确认】）。
7. 本轮为 C++ 语义移植 + Java 侧联调缺陷修复的结论回写；未改 Java 代码、未 commit、未归档 change。

## 关键类与职责

| C++ | 职责 |
| --- | --- |
| `CSSBattle::CheckLoadingTimeOut`（`SSBattle.cpp:413-420`） | 英雄初始化循环之后按 `c_un32MaxUserInBattle` 逐座位跳过 `piUser == NULL` 并调 `PostMsgToGC_BattleHeroInfo(piUser)` |
| `CSSBattle::PostMsgToGC_BattleHeroInfo`（`SSBattle_MsgPoster.cpp:54-88`） | 遍历 `m_asBattleUserInfo[].pcHero` 组 `BroadcastBattleHeroInfo.HeroInfo`，`pcUser != NULL` 时 `BroadMsgToGC`，否则 `SendMsgToOB` |
| `CSSBattle` 重连入口（`SSBattle.cpp:940`） | `OnAppearInSight` / `AddISSUserToSight` 后 `PostMsgToGC_BattleHeroInfo(piUser)` |
| `CSSGameUnit::NotifyKillHeroMsgToGC`（`SSGameUnit.cpp:530-543`） | `AddSSendData_HeroKills()` 后组 `HeroKills` 并 `BroadMsgToGC` |
| `CSSHero::ChangeCurHP`（`SSHero.cpp:1893-1997`） | 死亡后累加死亡数、解析 `pReasonHero`、调 `NotifyKillHeroMsgToGC`、组 `CurDeadTimes` 并广播 |
| `CSSBattle::CheckIfAced`（`SSBattle.cpp:873` / `SSBattle.h:315`） | 团灭判定，填 `ifAced`（本轮未对齐） |

| Java | 职责 |
| --- | --- |
| `BattleReconnectSnapshotService.broadcastBattleHeroInfoSnapshot()`（`:190-241`） | 既有 55 组包；以 `playerToHeroObjGuidMap` + `playerBattleStatsProvider` 填 12 个字段，走 `getBattleOutboundInternal().broadcast(battleId, ...)` |
| `BattleService.bootstrapBattleWorldIfNeeded`（`:1135-1140`） | 本轮新增开局调用点，紧邻 `sendInitialBattleDelayTimeToAll()` |
| `BattleNotifyService.notifyHeroKills`（`:527-540`） | 组 47，`guid=killerHeroObjGuid`、`kills=max(0,kills)` |
| `BattleNotifyService.notifyCurDeadTimes`（`:549-567`） | 组 48，`objguid/deadtimes/killer_camp/camp/reasonheroguid`，后三个状态字段保持缺省 |
| `UnitBroadcastListener.notifyHeroDeadTimes`（`:178-197`） | 死亡英雄分支，`resolveAssistHeroObjGuid(killer)` 求 `pReasonHero` 等价、`killerCamp` 取父英雄阵营 |
| `UnitBroadcastListener.syncPlayerKill`（`:208-223`） | `owner.recordKill(playerStats)` 后调 `notifyHeroKills` |
| `UnitBroadcastListener.resolveAssistHeroObjGuid`（`:275-296`） | Hero 直接返回自身 objguid，否则沿 `getMasterGuid()` 回溯到 Hero |
| `BattleNotifyGatewayImpl` → `SightSystem.sendMsgToAllWatcher` | `sendMsgToAllWatcher(Message,int)` 落到 `broadcast(identity.getBattleId(), ...)`，即 C++ `BroadMsgToGC` 等价 |

## 核心函数与调用链

**C++ 开局广播链**（`SSBattle.cpp:403-420`）：

```
英雄创建循环 :403-411（ChangeCP / SyncCpToCl / BroadTipsByType / SyncBattleDelayTime）
  → for i in c_un32MaxUserInBattle :413
      if (m_asBattleUserInfo[i].piUser == NULL) continue;         :415-418
      PostMsgToGC_BattleHeroInfo(m_asBattleUserInfo[i].piUser);    :419
        → 遍历 pcHero 组 HeroInfo（12 字段）  SSBattle_MsgPoster.cpp:58-77
        → pcUser != NULL ? BroadMsgToGC : SendMsgToOB              :78-85
```

`SSBattle.cpp:940` 重连路径同函数再发一次；`SSBattle_MsgPoster.cpp:76` 的 `headid` 取
`un32HeroTypeID`，`heroid` 取 `pHero->GetObjType()`（`SSBattle_MsgPoster.cpp:74-75`），二者不同源。

**C++ 击杀 / 死亡链**（`SSHero.cpp:1893-1997` + `SSGameUnit.cpp:530-543`）：

```
CSSHero::ChangeCurHP(pcReasonGO, ...) :1893
  → pReasonHero = pcReasonGO->TryCastToHero()                        :1897-1900
    NPC 且 GetFatherHeroGUID() > 0 时回溯到父英雄                    :1901-1908
  → DoChangeHP(...) 返回 eEC_GUDead 才继续                          :1929-1937
  → AddSSendData_DeadTimes(); m_n16ContinuousKill = 0                :1939-1940
  → 自身或 NULL 时 pReasonHero = GetLastValidHeroHurt()              :1942-1945
  → if (pReasonHero && IfEnemy(pReasonHero)) :1955
      NotifyKillHeroMsgToGC(pReasonHero->GetObjGUID(), pReasonHero)  :1957
        → AddSSendData_HeroKills()                          SSGameUnit.cpp:537
        → HeroKills.set_guid(killerGUID)/set_kills(un32HeroKills)    :539-542
        → BroadMsgToGC(HeroKills) = 47                              :543
      pReasonHero->SetHeroKillState() / AddTitelkills() ...          :1958-1963
  → n8Aced = GetCurBattle()->CheckIfAced(GetCampID())                :1975
  → CurDeadTimes 组 8 字段                                          :1982-1993
  → BroadMsgToGC(CurDeadTimes) = 48                                 :1994
  → CalculateKillResult(pReasonHero) / CalculateAssit(pReasonHero)   :1996-1997
```

**Java 修复后的链**：

```
BattleService.bootstrapBattleWorldIfNeeded
  → sendInitialBattleDelayTimeToAll()                             :1132
  → session.getReconnectSnapshotService().broadcastBattleHeroInfoSnapshot() :1139
      → getPlayerToHeroObjGuidMap() 逐条组 HeroInfo                BattleReconnectSnapshotService:195-233
      → getBattleOutboundInternal().broadcast(battleId, 55)        :237-240
UnitBroadcastListener.onDead 英雄分支 :69
  → syncPlayerDeath → owner.recordDeath(playerStats)
  → notifyHeroDeadTimes(unit, killer)                            :178
      → resolveAssistHeroObjGuid(killer) = pReasonHero           :184
      → owner.notifyService.notifyCurDeadTimes(...)              :195
          → outbound.sendMsgToAllWatcher(builder.build(), 48)    BattleNotifyService:566
UnitBroadcastListener.syncPlayerKill :208
  → victim instanceof Hero → owner.recordKill(playerStats)       :213-214
  → owner.notifyService.notifyHeroKills(killerHeroObjGuid, playerStats.getKills()) :221
      → outbound.sendMsgToAllWatcher(msg, 47)                    BattleNotifyService:539
```

## 算法语义 / 技术细节

1. **消息 ID 与协议字段**：`GSToGC.proto:54` `NotifyHeroKills=47`、`:55` `NotifyCurDeadTimes=48`、
   `:62` `BroadcastBattleHeroInfo=55`。`BroadcastBattleHeroInfo`（`:566-592`）的 `HeroInfo` 有
   `guid/nickname/level/deadtimes/campid/headid/hp/mp/pos/masterguid/kills/assist/heroid`
   与 `goodsinfo`；`HeroKills`（`:1278-1283`）为 `guid/kills`；`CurDeadTimes`（`:1286-1297`）为
   `objguid/deadtimes/killer_camp/reasonheroguid/ifAced/camp/herostate/herotitle`。
   全部 proto2 `optional`，缺省字段不下发也不影响反序列化。
2. **55 的字段来源**：C++ `guid` 取 hero objguid、`masterguid` 取座位 `un64Guid`、
   `nickname` 取 `stNickName`、`kills/deadtimes` 取 `GetSSendData()`、`assist` 取 `GetAssistNum()`、
   `heroid` 取 `GetObjType()`、`headid` 取座位 `un32HeroTypeID`。
   Java `broadcastBattleHeroInfoSnapshot()` 用 `playerToHeroObjGuidMap` 的 key 作 `masterguid`、
   value 作 `guid`；nickname / `heroid` / `headid` 从 `BattleUserInfo` 取，缺失时回退 `Hero` 字段，
   并额外填 `pos`（C++ 组包未设 `pos`，proto 有该字段）。
3. **C++ 逐座位各广播一次**：`SSBattle.cpp:413-420` 对每个非空座位都调一次，
   而 `PostMsgToGC_BattleHeroInfo` 组的是**同一份全量快照**且 `BroadMsgToGC` 面向全体 GC
   ⇒ 正常开局实际下发 N 份相同的 55；`AddInitPlayer`（`BattleingData.cs:157-182`）在 key 已存在时
   覆盖 nickname/level/kills/deaths/assist/headIcon/lastHit/campType 但不写 `Cp`，故冗余广播不重置 CP。
   Java 只在 bootstrap 收尾广播一次，属**有意收敛**，未做逐帧等价对抗验证（见【待确认】）。
4. **广播出口分层**：55 由 `getBattleOutboundInternal().broadcast(battleId, ...)` 直接发；
   47/48 由 `sendMsgToAllWatcher(Message,int)` → `BattleNotifyGatewayImpl:93` →
   `SightSystem.sendMsgToAllWatcher:1183-1190` → `getBattleOutboundInternal().broadcast(
   identity.getBattleId(), ...)`。二者都等价 C++ `BroadMsgToGC`，
   SHALL NOT 引入额外 battleId 参数或让 `BattleSession` 承载业务；与 `CurCP` 的
   `SendMsgToSelfAndOB`（`sendToHeroOwnerAndObservers`）不是同一层。
5. **`pReasonHero` 等价**：C++ `SSHero.cpp:1897-1908` 先 `TryCastToHero()`，NPC 时按
   `GetFatherHeroGUID()` 回溯；`:1942-1945` 再用 `GetLastValidHeroHurt()` 兜底 6 秒 killer fallback。
   Java `resolveAssistHeroObjGuid(GameUnit)` 按 `instanceof Hero` / `getMasterGuid()` 回溯到 Hero，
   `notifyHeroDeadTimes` 的 `killerCamp` 优先取父英雄阵营；`syncPlayerKill` 在归不到父英雄时
   回退 `attacker.getObjectId()`。**6 秒 killer fallback 不在本轮范围**，
   SHALL NOT 写成「归因链逐句等价」。
6. **数值口径**：47 的 `kills` 是 `AddSSendData_HeroKills()` 之后的累加值，48 的 `deadtimes` 是
   `AddSSendData_DeadTimes()` 之后的累加值；Java 分别取 `playerStats.getKills()`（在
   `recordKill` 之后）与 `playerStats.getDeaths()`（在 `recordDeath` 之后），量纲与时序一致。
   两个 notify 方法都对 `<=0` 的 guid 早退、对数值做 `Math.max(0, ...)`，`reasonheroguid > 0` 才 set。
7. **`ifAced` / `herostate` / `herotitle` 的消费面**：Unity `OnNetMsg_NotifyCurDeadTimes` 把三者
   传给 `MsgInfoManager.SetKillDeathPlayer(herostate, killer_camp, targetID, killID, ifAced,
   (EHeroKillTitle)herotitle)`，即连杀播报 / 团灭表现 / 称号；C++ 分别由
   `CheckIfAced(GetCampID())`、pReasonHero 的 `GetHeroKillState()` 与 `GetCurTitel()` 得出。
   本轮 Java 保持缺省，战绩数值本身不受影响。

## 为什么这样设计

- C++ 把 55 放在**英雄初始化循环之后**而不是循环内，是因为它要组的是全体英雄的**榜单快照**
  （遍历所有 `pcHero`），必须等 6 个座位的英雄都创建完；而 `CurCP`/`BattleDelayTime` 是玩家私有态，
  放在循环内单播。这解释了「四条开局同步已对齐而 CP 仍显示 9 万多」并不矛盾：
  `CurCP` 正确但客户端没有 `CpDic` 条目可写。
- 47/48 用 `BroadMsgToGC` 而 `CurCP` 用 `SendMsgToSelfAndOB`，是因为击杀/死亡是**全战场榜单事件**，
  `UIGameBattleInfo` 与 `UIViewerBattleInfo` 都要刷新；55 的 `pcUser` 形参只用于区分
  OB 分支（非 NULL → `BroadMsgToGC`，NULL → `SendMsgToOB`），并非按玩家单播。
- 55 同时服务开局与重连（`SSBattle.cpp:940`），Java 把组包集中在
  `BattleReconnectSnapshotService` 并只补开局调用点，避免复制第二份组包逻辑；
  `BattleSession` 保持薄 facade（红线：只做线程边界 + 系统装配 + facade）。
- 实时消息（47/48）与榜单快照（55）分工明确：前者做增量数值刷新、后者做条目建立与全量初值，
  SHALL NOT 用「每次击杀重发 55」替代 47。
- `resolveAssistHeroObjGuid` 复用既有助攻归因的父英雄回溯，使 `reasonheroguid` / `guid` 与
  `HeroKills` 的口径和 `BattleUserInfo` 统计一致，避免新造一份全局反查表。

## 优点 / 局限 / 坑点

- 优点：55 组包复用既有重连实现，只增一个开局调用点；47/48 复用
  `sendMsgToAllWatcher` 既有出口，不改协议、不改线程模型、不改 `BattleSession`；
  三条消息互相独立，缺哪条都能从 gate 日志按 msgId 精确定位。
- 坑点 1：**CP 值正确 ≠ CP 显示正确**。服务端 `person_cp=400000` 抓包已实证，但客户端
  `AddPlayer` 不建条目，缺省 `CPLabel` 保留 prefab 文本「9 万多」；仅凭抓包 `CurCP` 或
  只补四条开局同步都会误判为已修复。
- 坑点 2：`AddPlayer` 在 `GetCamp(sGUID)` 返回 null 时静默 return，且在
  `!EntityManager.AllEntitys.ContainsKey(sGUID)` 时再 return（`BattleingData.cs:96-99`），
  客户端无任何报错 ⇒ 只能靠消息计数（55/47/48 全 0）定位。
- 坑点 3：`PostMsgToGC_BattleHeroInfo` 的参数名 `pcUser` 容易被误读成「单播给该玩家」，
  实际只用作 `NULL` 判定的 OB 分支开关；Java 收敛成一次广播与该语义不冲突。
- 局限：`ifAced`/`herostate`/`herotitle`、6 秒 killer fallback、`NotifyKillNPC`(96) 的
  本轮范围外语义仍按既有文档登记（96 的 Java 侧 `notifyKillNPCChanged` 已存在，本轮不动）。

## Java 迁移提示

- 开局英雄入场收尾 SHALL 下发 `BroadcastBattleHeroInfo`(55)，SHALL NOT 只在
  `BattleCommandAccessImpl` 重连路径下发；`heroInfo` SHALL 覆盖所有已绑定英雄。
- 英雄击杀英雄后 SHALL 广播 `HeroKills`(47)，`guid` 为击杀者英雄 objguid（召唤物击杀归到父英雄）、
  `kills` 为累加后的值；英雄死亡后 SHALL 广播 `CurDeadTimes`(48)，`deadtimes` 为累加后的值。
- 47/48 SHALL 走 `sendMsgToAllWatcher(Message,int)` 对齐 `BroadMsgToGC`，
  SHALL NOT 用 `sendToHeroOwnerAndObservers`（那是 `SendMsgToSelfAndOB`）；
  SHALL NOT 引入额外 battleId 参数或让 `BattleSession` 承载业务。
- `ifAced` / `herostate` / `herotitle` 属连杀与团灭状态机制（`CheckIfAced` / `HeroKillState`），
  本轮 SHALL 保持 proto2 可选字段缺省，SHALL NOT 记为已对齐；若要补发另开 change。
- 状态与组包应继续集中在 `BattleReconnectSnapshotService` / `BattleNotifyService`，
  事件接线继续在 `UnitBroadcastListener`，不在多个 tick system 里散落下发。

## 本轮验证与运行实证

- 决定性实证（修复前，用户局 `battleId=1`，2026-12-06 21:13）：gate 日志
  `49` 2 次、`235` 1 次、`129` 1 次，`55`/`47`/`48`/`96`/`131`/`56` 全 0；
  临时打印 `CurCP` payload `083110711880b5182000` 解出 `person_cp=400000` 后已还原诊断代码；
  客户端 `output_log.txt` 21:16 已无 `can not find the resource` / `Handle Error msgid: 12`。
- 代码：新增 `BattleService.java` 开局调用点、`BattleNotifyService.java` 两个 notify、
  `UnitBroadcastListener.java` 两处接线 + 私有方法；定向测试
  `BattleHeroInfoBroadcastTest`（4 例：47/48 组包、`sendMsgToAllWatcher` 出口、开局 55 接线源码锁）
  与既有 `BattleUnitEventBridgeServiceTest` 补的 2 个 verify；真红 5 例 FAILURES 后恢复重绿
  （10 例 0 失败）。
- 门禁：全量 `mvn test` 1788 例 0 失败；`python scripts/ci/check_all.py` 12 步全绿
  （hotswap-shape scanned=1296 violations=0、java-size allowlist=2 stale=0、docs violations=0）；
  `openspec validate --changes --specs` 164 passed 0 failed。
- 修复后运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle battleId=89200`
  （gate `session=1026`）：22:10:59.275 `Forwarded message 55`，紧邻 49/235/129；
  22:10:15~22:11:28 共 5 次 `Forwarded message 48`、22:11:28.522 `Forwarded message 47`
  （紧随一次 48）。另一次 `battleId=89100` 的 55 到达 Gate 时假客户端已失活，
  仅记 `Client 1007 not found or disconnected`。

## 【待确认】（规则 5，不写成确定结论）

1. **`ifAced` / `herostate` / `herotitle` 本轮不下发**：属连杀与团灭状态机制
   （`CheckIfAced`（`SSBattle.cpp:873`）/ `SetHeroKillState` / `GetHeroKillState` / `GetCurTitel`），
   proto2 可选字段保持缺省；Unity `MsgInfoManager.SetKillDeathPlayer` 的播报与团灭表现未验证，
   SHALL NOT 写成「已对齐」，需后续批次另开 change。
2. **真机全流程联调未在本轮闭环**：由用户实证给出；本轮以定向测试 + 生产落点 + gate 运行实证
   替代，「CP 标签显示 400 / 击杀、被击杀数值实时更新」由消息等价性与客户端消费口径推断，
   SHALL NOT 写成「真机全流程联调已通过」；55/47/48 到达客户端后的 UI 表现未逐项复验。
3. **C++ 逐座位 N 次广播 vs Java 一次广播**：`SSBattle.cpp:413-420` 与
   `PostMsgToGC_BattleHeroInfo` 的组合会下发 N 份相同全量快照，Java 只广播一次；
   客户端 `AddInitPlayer` 的覆盖语义使其看似幂等，但未做对抗验证逐帧核对。
4. **6 秒 killer fallback**：C++ `GetLastValidHeroHurt()`（`SSHero.cpp:1493`）与
   `m_sRecentlyHurtbyHeroMap` 的兜底归因不在本轮范围，Java `resolveAssistHeroObjGuid`
   只做父英雄回溯；`pReasonHero` 是否逐句等价未做对抗验证。
5. **55 的 `pos` / `goodsinfo`**：Java 组包额外填 `pos`，C++ 组包不设；`goodsinfo` 两侧均未组。
   客户端 `OnNetMsg_BroadcastBattleHeroInfo` 会遍历 `goodsinfo` 调 `AddPlayer(..., Goods)`，
   该项是否需要在后续批次补齐未验收。

## 越界发现（仅报告，doc-syncer 不改）

- `details/03-伤害结算-击杀与助攻归因链.md` 结论摘要里「未看到完整的 `HeroKills/CurDeadTimes`
  实时协议链」是该文件成文时的历史判断；本轮已补齐 47/48 与开局 55，按「只增不改留档」不回改
  该文档原文，需要时另开轮次补充指针。
- `96 NotifyKillNPC`（`SSHero.cpp:1800-1807` 的 `AddKillNPC`）走 `SendMsgToSelfAndOB`，
  Java 侧 `BattleNotifyService.notifyKillNPCChanged` 已存在，本轮不动；与 47 的 `BroadMsgToGC`
  分层不同，SHALL NOT 把两者合并。
- 本轮只做块 A；用户现象 #2 泉水回血、#4 我方箭塔实例化属后续批次，SHALL NOT 记入本轮结论。

## 源码定位

C++ / 配置（只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `SceneServer/SSBattleMgr/SSBattle.cpp` | `:413-420` / `:940` | 开局逐座位 `PostMsgToGC_BattleHeroInfo` / 重连再发一次 |
| `SceneServer/SSBattleMgr/SSBattle.cpp` | `:873` | `CheckIfAced`（本轮未对齐） |
| `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp` | `:54-88` | `BroadcastBattleHeroInfo`(55) 组 12 字段与 `BroadMsgToGC` / `SendMsgToOB` |
| `SceneServer/SSBattleMgr/SSGameUnit.cpp` | `:530-543` | `NotifyKillHeroMsgToGC` → `HeroKills`(47) |
| `SceneServer/SSBattleMgr/SSHero.cpp` | `:1893-1908` / `:1939-1945` / `:1955-1963` / `:1975-1997` | `pReasonHero` 解析、死亡计数、击杀广播、团灭判定、`CurDeadTimes`(48) |
| `SceneServer/SSBattleMgr/SSBattle.h` | `:315` / `:474` | `CheckIfAced` / `PostMsgToGC_BattleHeroInfo` 声明 |

Unity（只读绝对路径根 `C:/lastWar/Server_2015021/unity_lastwar/`）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs` | `:2233-2253` | `OnNetMsg_BroadcastBattleHeroInfo` → `AddInitPlayer` |
| `Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs` | `:2484-2511` / `:2516-2538` / `:2542` | `OnNetMsg_NotifyHeroKills` / `OnNetMsg_NotifyCurDeadTimes` / `OnNetMsg_NotifyCurCP` |
| `Assets/Scripts/GameView/GamePlay/GamePlayWindow.cs` | `:380-390` | `SetCp()` 取 `CpDic[player.GameObjGUID].Cp` |
| `Assets/Scripts/GameData/BattleingData.cs` | `:85-105` / `:147-182` / `:184-208` | `AddPlayer` / `AddInitPlayer` / `GetCamp` |

协议（只读绝对路径 `C:/lastWar/Server_2015021/java_last-war/common/src/main/proto/GSToGC.proto`）：

| 行号 | 语义 |
| --- | --- |
| `:54` / `:55` / `:62` | `NotifyHeroKills=47` / `NotifyCurDeadTimes=48` / `BroadcastBattleHeroInfo=55` |
| `:566-592` / `:1278-1283` / `:1286-1297` | 三个 message 的字段定义 |

Java 落点（`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/`，本轮实证存在）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `service/BattleService.java` | `:1135-1140` | 开局收尾调 `broadcastBattleHeroInfoSnapshot()` |
| `system/BattleReconnectSnapshotService.java` | `:190-241` | 既有 55 组包与 `broadcast` 出站 |
| `system/BattleNotifyService.java` | `:527-540` / `:549-567` | `notifyHeroKills`(47) / `notifyCurDeadTimes`(48) |
| `system/UnitBroadcastListener.java` | `:69` / `:178-197` / `:208-223` / `:275-296` | 死亡接线 / 击杀接线 / 父英雄回溯 |
| `world/BattleCommandAccessImpl.java` | `:76` | 既有重连路径的 55 调用点 |

交叉引用：对照表 `08-Java迁移代码对照表.md` §38；索引
`details/00-索引与写作约定.md`「移植结论沉淀（2026-12-06）：change `fix-battle-hero-info-broadcast`」；
主文档 `02-C++战斗状态机与Battle生命周期.md` §19；
导航入口 `docs/cppToJava/servers/scene/00-索引.md` 同名登记章节；
四条开局同步 `details/02-Battle主循环-英雄初始CP与开局四条同步.md`；
击杀助攻归因 `details/03-伤害结算-击杀与助攻归因链.md`。
