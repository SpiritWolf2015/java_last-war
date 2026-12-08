---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-06
---

# 02 - Battle主循环：英雄初始 CP 与正常开局的四条开局同步

> 本文沉淀 openspec change `fix-battle-static-and-economy-sync`（已实施、活动待归档）的 C++ 语义与 Java 落点。
> C++ / 配置 / Unity 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`（Unity 根
> `C:/lastWar/Server_2015021/unity_lastwar/`）；C++ 行号 2026-12-06 经 ss 专用检索脚本
> `search_scene_server.py` 实测（SCANNED FILES 273 / 199，非空）并逐段 Read 复核。
> 检索排除 `CommonCPlus/` 与 `ThirdFunc/`；`FBAll_Const.h` 按常量出处单独引用。

## 背景与范围

用户反馈移动修复成功后战斗场景仍有四个现象：箭塔未实例化、无法购买道具且没有约 10 多秒的出门装时间、
游戏时间恒 `00:00`、英雄初始 CP 约 9 万多。本轮实证后三者的共同根因是**正常开局路径缺 C++ `CSSBattle`
的四条开局同步**，而 Java 侧只在**重连快照**路径下发时间快照。

本文聚焦「英雄创建循环 → 开局四条下行 → rush 解锁 tick → 客户端消费口径」这一条窄链；
不覆盖重连快照的分层顺序（见 `details/02-Battle主循环-重连世界快照与AOI恢复细节.md`）、
出兵三路开关与总闸（见 `details/09-出兵系统-SS功能开关与出生Tick门控.md`）、
`CurCP` 的广播分层 helper（见 `details/07-视野与广播系统-广播分层与消息路由.md`）。

## 结论摘要

1. C++ 英雄初始化循环 `SSBattle.cpp:403-410` 依次做 `ChangeCP(eCPCP_Personnal, c_n32DefaultPerCp * 1000)`、
   `SyncCpToCl()`、`BroadTipsByType(eTips_ObjAppear)`、`SyncBattleDelayTime(piUser)`；
   `c_n32DefaultPerCp = 400`（`CommonCPlus/Include/FBAll_Const.h:163`）⇒ 初始 `PersonCP=400000`。
2. 第四条同步在 tick：`SSBattle.cpp:553-562` 解锁 `m_bIsCanRushNpc` 时
   `m_BattleRushNpcTime = tUTCMilsec + GetUICInitSpanTime()` 并循环 `SyncBattleSpanTime(piUser)`。
   加上前三条，正常开局 SHALL 复刻 **初始 `PersonCP` → `CurCP`(49) → `BattleDelayTime`(235) →
   解锁时 `BattleSpanTime`(129)** 这四条开局同步，SHALL NOT 只在重连快照路径下发时间快照。
3. 修复前 Java 只在重连快照路径调用 `refreshBattleRushTimingState` 与两个 send 方法 ⇒ 开局不下发
   `BattleDelayTime`、解锁时不下发 `BattleSpanTime`、`CurCP` 从未下发、`personalCp` 恒 0。
4. `CurCP` 是客户端 CP 标签唯一写入口（`OnNetMsg_NotifyCurCP` 按 `/1000` 显示）；未下发时 `CPLabel`
   保留 UI prefab 初始文本；`personalCp=0` 也让 `BattleGoodsRuleUtils.consumeBuyGoodsCp` 拒绝购买。
5. 客户端 `GamePlayCtrl.BattleDelayTimeBegin(delayTime/1000)` 启动出门装倒计时；
   `GameTimeData.UpdatePlayTime(spanTime)` 用 `TimeStart = time - STCTimeDiff` 从 0 起计时。
6. tick 接线：`BattleLifecycleCoordinator.updateBattleState` → `BattleSession.processRushTimingTick`
   （薄 facade）→ `BattleTickDispatcher.dispatchRushTimingTick` →
   `BattleReconnectSnapshotService.tickBattleRushTiming`，解锁瞬间只广播一次。
7. #1 箭塔未实例化经实证是**客户端 output 资源包缺 prefab**，服务端 14 条静态建筑与 GOAppear 下发正确，
   按铁律不改 Unity、Java 侧无可修项；本轮不写成服务端已修复（见文末【待确认】）。

## 关键类与职责

| C++ | 职责 |
| --- | --- |
| `CSSBattle::CheckLoadingTimeOut` 的英雄创建循环（`SSBattle.cpp:403-411`） | 每个入场英雄 `AddHero` 后写初始 CP、下发 `CurCP`、广播出现提示、单播开局延迟 |
| `CSSHero::SyncCpToCl`（`SSHero.cpp:2127-2134`） | 组 `GSToGC.CurCP`：`targetguid=GetObjGUID()`、`person_cp=m_sServiceData.PersonCP`、`team_cp=TeamCP`，走 `SendMsgToSelfAndOB` |
| `CSSBattle::SyncBattleDelayTime`（`SSBattle_Scene.cpp:147-161`） | 组 `BattleDelayTime.delaytime`，`>0` 才 `PostMsgToGCLIULU` 单播 |
| `CSSBattle::SyncBattleSpanTime`（`SSBattle_Scene.cpp:135-145`） | 仅在 `m_bIsCanRushNpc` 为真时组 `BattleSpanTime.spantime=m_BattleRushNpcTime` 单播 |
| `CSSCfgMgr::GetSSMapFuncDelayTimeCfg`（`SSCfgMgrExt.cpp:563-570`） | `eDelay_Solder` 返回 `itr->second.mSoldeDelay`，来自 `conf/CSBattleMgr/MapConfig/SS_DelayConfig.xml` 的 `BatmanDelay` |

| Java | 职责 |
| --- | --- |
| `BattleServiceConsts.DEFAULT_PERSONAL_CP` | `400 * 1000`，按 J1 放 `*Consts` 顶层类 |
| `BattleService.bootstrapBattleWorldIfNeeded` | 英雄入场后写 `personalCp` + `notifyCurCp`；收尾开局 delay 广播 |
| `BattleReconnectSnapshotService` | 既有 rush 状态机 + 两个快照组包；本轮增开局广播与 tick 解锁广播 |
| `BattleTickDispatcher.dispatchRushTimingTick` | tick 分发，持有 `BattleReconnectSnapshotService` |
| `BattleSession.processRushTimingTick` | 单行 facade（红线：只做线程边界 + 系统装配 + facade） |
| `BattleLifecycleCoordinator.updateBattleState` | IN_PROGRESS tick 编排调用点 |

## 核心函数与调用链

**C++ 开局链**（`CSSBattle::CheckLoadingTimeOut` 英雄创建循环，`SSBattle.cpp:403-411`）：

```
AddHero(...)                                    （符文 AddBaseGroup 之后）
  → pcHero->ChangeCP(eCPCP_Personnal, c_n32DefaultPerCp * 1000)   :404
  → m_asBattleUserInfo[i].pcHero = pcHero                          :405
  → pcHero->SyncCpToCl() → GSToGC.CurCP(49) via SendMsgToSelfAndOB :408 / SSHero.cpp:2127-2134
  → BroadTipsByType(eTips_ObjAppear)                               :409
  → SyncBattleDelayTime(piUser) → GSToGC.BattleDelayTime(235)      :410 / SSBattle_Scene.cpp:147
```

**C++ 解锁链**（battle tick，`SSBattle.cpp:553-568`）：

```
if (FALSE == m_bIsCanRushNpc && tUTCMilsec - m_tBattleStateTime
        >= GetSSMapFuncDelayTimeCfg(eDelay_Solder, GetBattleMapId()))    :553-555
  → m_bIsCanRushNpc = TRUE                                              :557
  → m_BattleRushNpcTime = tUTCMilsec + GetUICInitSpanTime()              :558
  → for each user: SyncBattleSpanTime(piUser) → BattleSpanTime(129)      :559-562
if (TRUE == m_bIsCanRushNpc) OnAllNPCFunc(tUTCMilsec)                    :565-568
```

重连路径 `SSBattle.cpp:919-920` 同样调用 `SyncBattleDelayTime` + `SyncBattleSpanTime`，
即两条时间消息本来就同时服务开局/重连，Java 此前只在重连实现了这一半。

**Java 修复后的链**：

```
BattleService.bootstrapBattleWorldIfNeeded
  → GameUnitUtils.setPersonalCp(heroUnit, DEFAULT_PERSONAL_CP)        BattleService.java:1108
  → session.notifyCurCp(objGuid, personalCp, teamCp) → CurCP(49)       :1109
  → session.getReconnectSnapshotService().sendInitialBattleDelayTimeToAll() → BattleDelayTime(235) :1132
BattleLifecycleCoordinator.updateBattleState :103
  → BattleSession.processRushTimingTick :682-684 （单行 facade）
  → BattleTickDispatcher.dispatchRushTimingTick :111-113
  → BattleReconnectSnapshotService.tickBattleRushTiming :124-135
      → refreshBattleRushTimingState(nowMillis)
      → if (!wasUnlocked && battleRushNpcUnlocked)
            for each player: sendBattleSpanTimeSnapshotToUser → BattleSpanTime(129)
```

装配链：`BattleAssembler.java:286-287` 把 `reconnectSnapshotService` 传给 `BattleTickDispatcher`
构造器（`:36` 字段 / `:48` 入参 / `:55` requireNonNull），SHALL NOT setter 桥接或容器反查。

## 算法语义 / 技术细节

1. **初始 CP 的量纲**：`c_n32DefaultPerCp=400`（`FBAll_Const.h:163`），`ChangeCP` 乘 `1000`
   ⇒ `PersonCP=400000`；客户端 `OnNetMsg_NotifyCurCP` 用 `SetCp(pMsg.person_cp / 1000)` 显示 400。
   `ChangeCP` 的其它调用点都为负值消耗（吸附 `SSAI_Hero.cpp:524`、被动 `SSPassiveSkill.cpp:120`、
   技能 `SSSkill.cpp:71`、GM `SSBattleMgr_CSGMMsg.cpp:92`），开局 `:404` 是唯一的正值初始化点。
2. **`SyncBattleDelayTime` 的时间模型**：`delayTime = GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId) - spanTime`，
   `spanTime = m_eBattleState == eSSBS_Playing ? (curTime - GetBattleStateStartTime()) : 0`
   （`SSBattle_Scene.cpp:151-154`），`delayTime <= 0` 直接 return（`:155-156`）。
   开局英雄创建循环里还没有置 Playing ⇒ `spanTime=0`、下发完整 `BatmanDelay`。
   `SS_DelayConfig.xml:9-14` map 1001 `BatmanDelay=15000`（1000 为 0、1002 为 15000），
   `SSCfgMgrExt.cpp:568-570` 把它作为 `eDelay_Solder` 的 `mSoldeDelay` 返回 ⇒ 用户所述「大概 10 多秒」。
3. **`SyncBattleSpanTime` 的门禁与量纲**：`!m_bIsCanRushNpc` 直接 return
   （`SSBattle_Scene.cpp:139-140`），`set_spantime(m_BattleRushNpcTime)`（`:142`）是**服务器绝对毫秒**
   （`tUTCMilsec + GetUICInitSpanTime()`），Java 用 `System.currentTimeMillis()` 同源。
4. **客户端消费口径**（Unity 只读）：`OnNetMsg_NotifyBattleDelayTime` →
   `GamePlayCtrl.BattleDelayTimeBegin(delayTime / 1000)` → `eGameEvent_BattleTimeDownEnter`；
   `OnNetMsg_NotifyBattleSpanTime` → `GameTimeData.UpdatePlayTime(spanTime)`，
   `TimeStart = time - STCTimeDiff`，`GetNowTime() - TimeStart` 每秒推进 `gametTime` ⇒ 游戏时间从 0 起计时。
   `OnNetMsg_NotifyCurCP`（`MsgHandler.cs:2542-2572`）是 CP 唯一写入口：
   `SetCp(pMsg.person_cp / 1000)` + `BattleingData.AddPlayer(targetID, ..., BattleDataType.Cp)`；
   `BattleingData.AddPlayer(..., BattleDataType.Cp)` 全库仅此 1 处，`NotifyHeroInfo` 只写 level/exp/fury。
5. **Java rush 状态机**（既有，非本轮新增）：`setBattleRushDelayMillis`（负值归零）由
   `CommonWildMonsterConfigManager.applyToSession` 注入；`initializeRushTiming(nowMillis)` 由
   `BattleSession.startBattle` 调用，写 `battleInProgressStartTimeMillis`、按 delay<=0 直接解锁；
   `refreshBattleRushTimingState` 按单标量 CD 推进，解锁时 `battleRushNpcTimeMillis = nowMillis`。
   修复前 `refreshBattleRushTimingState` 只在重连里调用 ⇒ 正常 tick 不推进，
   `battleRushNpcUnlocked` 永不为 true、`battleRushNpcTimeMillis=0`。
6. **本轮组包复用**：抽出 `sendBattleDelayTimeToUser(playerGuid, delayMillis)` 组
   `GSToGC.BattleDelayTime` 并经 `outboundGateway.getBattleUnicastOutboundInternal().sendToUser` 单播；
   开局 `sendInitialBattleDelayTimeToAll()` 下发完整 `battleRushDelayMillis`（不依赖
   `battleInProgressStartTimeMillis`），重连 `sendBattleDelayTimeSnapshotToUser` 下发
   `battleRushDelayMillis - elapsedMillis`；两者共用同一组包。
7. **只广播一次**：`tickBattleRushTiming` 先记 `wasUnlocked`，`refreshBattleRushTimingState` 后只在
   `!wasUnlocked && battleRushNpcUnlocked` 的首次解锁遍历 `getPlayerToHeroObjGuidMap().keySet()` 广播
   `BattleSpanTime`，对齐 C++ `:553` 的 `FALSE == m_bIsCanRushNpc` 门禁。

## 为什么这样设计

- C++ 把初始 CP 与三条开局消息放在**英雄创建循环内**，是因为它们都是「该英雄/该玩家入场即需的私有态」：
  `CurCP` 走 `SendMsgToSelfAndOB`、`BattleDelayTime` 单播 `piUser`，与 `GOAppear` 的 watcher 广播分层不同。
- `SyncBattleDelayTime` 用「配置延迟减去 Playing 已流逝时间」而不是写死常量，使重连时下发的是**剩余**
  倒计时；开局 `spanTime=0` 自然得到完整值，同一函数服务两条路径。
- `BattleSpanTime` 用绝对 UTC 毫秒而非「已进行时长」，客户端再用 `STCTimeDiff` 折算本地起点，
  避免逐帧累加漂移；这也是 `m_BattleRushNpcTime` 在解锁瞬间一次性确定、之后只重发快照的原因。
- Java 保持 `BattleSession` 只做薄 facade、`BattleReconnectSnapshotService` 承载状态机与组包，
  是遵守 `BattleSession拆分开发规则.md` 与编译期 DI 图既有形态；tick 编排统一在
  `BattleLifecycleCoordinator.updateBattleState` 的既有 IN_PROGRESS 心跳里，SHALL NOT 另起阶段时钟。
- `eDelay_Solder` 语义耦合既有的坑仍在：同一 `BatmanDelay` 既是 `m_bIsCanRushNpc` 开门阈值、
  `SSSolderSev` CD 初值，又是客户端倒计时（见 `details/09-出兵系统-小兵刷新触发与出生点.md`），
  改出兵延迟会连带影响倒计时显示。

## 优点 / 局限 / 坑点

- 优点：开局路径与重连路径共用同一状态机与同一组包方法，只有「下发完整值 / 剩余值」和触发时机不同；
  四条下行互相独立，`CurCP` 只服务 CP 标签与购买门禁，`BattleDelayTime` / `BattleSpanTime` 只服务计时。
- 坑点 1：`CurCP` 从未下发时 `CPLabel` 保留 UI prefab 初始文本，看起来像「有 9 万多 CP」却买不了东西，
  极易被误判为商店/道具配置问题；`133 NotifyGoodsCfgInfo` / `89 NotifyHeroGoodsInfo` 全局 0 次也不是本轮缺口
  （C++ SceneServer 无下发点、Unity `MsgHandler` 无这两个 case，商店道具列表来自客户端本地配置）。
- 坑点 2：`m_bIsCanRushNpc` 时间总闸与 `BattleSpanTime` 解锁广播是**同一时刻**的两件事，
  但落点不同：出兵总闸在 `BattleSpawnSystem#tick`（`details/09-出兵系统-SS功能开关与出生Tick门控.md`），
  解锁广播在 `BattleReconnectSnapshotService.tickBattleRushTiming`；SHALL NOT 把三层节奏合并。
- 局限：Java 全库无 `GetUICInitSpanTime()`（`SSWorkThreadMgr.h:87`）等价量，
  `BattleSpanTime` 用解锁时刻替代，是 `08` §33.3 已登记的**有意偏差 +【待确认】**，SHALL NOT 硬造配置。

## Java 迁移提示

- 正常开局路径 SHALL 下发四条同步，SHALL NOT 只在 `sendReconnectBattleTimingSnapshots` 里下发；
  初始 `person_cp` SHALL 为 `c_n32DefaultPerCp * 1000 = 400000`，否则
  `BattleGoodsRuleUtils.consumeBuyGoodsCp` 的 `hero.getPersonalCp() >= cost` 判定恒拒。
- `BattleDelayTime` 的 `delayTime` SHALL 取 `SS_DelayConfig.xml` 的 `BatmanDelay`（map 1001 为 15000），
  开局发完整值、重连发剩余值；`BattleSpanTime` 的 `spanTime` SHALL 是服务器绝对毫秒。
- tick 接线 SHALL 复用既有 IN_PROGRESS 心跳；`BattleSession` SHALL 只加单行 facade；
  解锁广播 SHALL 只在首次解锁发生一次，SHALL NOT 每 tick 重发。
- #1 静态建筑实例化：服务端 SHALL 保持 14 条静态 NPC 与 `MapObjCfg.xml` 一致、每条 GOAppear `count=1`；
  客户端资源包缺 prefab 导致的 `Handle Error msgid: 12` SHALL 记录为客户端资源问题，
  Java 侧 SHALL NOT 伪造 `obj_type_id` 映射或改动只读 Unity 源。
- 状态与组包应继续集中在 `BattleReconnectSnapshotService`，避免把时间源散落到多个 tick system。

## 本轮验证与运行实证

- 代码：7 个生产文件 + 1 个新增测试 `BattleOpeningEconomySyncTest`（5 例）；真红验证临时回退 5 处
  （常量改 0、开局 delay 空实现、解锁广播禁用、编排调用去掉、bootstrap 的 `setPersonalCp` 去掉）
  ⇒ `Tests run: 5, Failures: 5`，恢复后重绿。
- 门禁（据 change `design.md` 实施复核）：全量 `mvn test` BUILD SUCCESS；
  `check_all.py` 12 步 ALL CHECKS PASSED；`openspec validate --changes --specs` 162 passed 0 failed。
- 修复前 gate 日志 `Forwarded message 49/235/129` 全局计数均为 **0**；修复后注入 `battleId=88900`
  （gate 真实客户端 `session=1051`）：
  ```text
  17:15:41.125 Forwarded message 49  to client 1051   # CurCP
  17:15:41.138 Forwarded message 235 to client 1051   # BattleDelayTime(15000)
  17:15:56.146 cannot forward message 129             # BattleSpanTime，+15s 解锁时刻到达 Gate
  ```
  `[BATTLE_BOOTSTRAP] done: battleId=88900, reason=timeout, heroes=6, players=6` 在 17:15:41.137。
  129 的 `cannot forward` 是注入脚本保持的假客户端连接被 Gate 判定失活，不影响「SS 已在解锁时刻下发」的结论。

## 【待确认】（规则 5，不写成确定结论）

1. **客户端资源 / #1 箭塔未实例化**：客户端 `output_log.txt` 报
   `can not find the resourceMonsters/Jianta_B`(2 次) / `Monsters/Altar_B`(2 次)，
   随后 `Handle Error msgid: 12`(4 次)，栈 `GameObjectPool:GetGO` → `EntityManager:CreateEntityModel`
   → `OnNetMsg_NotifyGameObjectAppearCoroutine`；`resources.assets` 里 `Jianta_A/B`、`Altar_A/B`
   只出现在 NPC 配置表 XML，无对应 prefab。服务端 `loadMapConfigNpc` 的 14 条静态建筑、
   `objTypeId` 与 `MapObjCfg.xml` 一致、GOAppear 下发正确，Java 侧无可修项；按铁律不改 Unity。
   本条为**客户端 output 资源包缺失**性质的说明，SHALL NOT 写成「服务端已修复」或「箭塔已实例化」。
2. **真机联调未闭环**：本轮以定向测试 + 全量回归 + gate 日志实证替代 Unity 真机联调，
   「CP 标签显示 400 / 出门装倒计时 15s / 游戏时间正常推进」由消息等价性推断，
   SHALL NOT 写成「真机联调已通过」；129 到达客户端后的表现未复验。
3. **`GetUICInitSpanTime()` 补偿量**：沿用 `08` §33.3 登记的有意偏差（`BattleSpanTime` 用解锁时刻替代），
   若真机发现客户端计时偏差另开 change 重评。
4. **解锁广播的玩家集**：`tickBattleRushTiming` 遍历 `getPlayerToHeroObjGuidMap().keySet()`，
   与 C++ `:559-562` 的 `m_asBattleUserInfo[]`（`piUser == NULL` 由 `SyncBattleSpanTime` 首行判空）
   是否逐座位等价未做对抗验证。

## 越界发现（仅报告，doc-syncer 不改）

- 133 `NotifyGoodsCfgInfo` / 89 `NotifyHeroGoodsInfo` 全局 0 次不是本轮缺口；商店道具列表来自客户端本地配置，
  无需 Java 侧补发。相关 C++ `GetHeroGoodsInfo`（`SSHero.cpp:1839-1866`）服务道具私有快照，不在四条开局同步内。
- `SSBattle.cpp:409` 的 `BroadTipsByType(eTips_ObjAppear)` 未在本轮 Java 落点里显式对齐，
  属英雄出现提示面，不在四条开局同步范围内，留待后续考古。

## 源码定位

C++ / 配置（只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `SceneServer/SSBattleMgr/SSBattle.cpp` | `:403-411` | 英雄创建循环：`ChangeCP` / `SyncCpToCl` / `BroadTipsByType` / `SyncBattleDelayTime` |
| `SceneServer/SSBattleMgr/SSBattle.cpp` | `:553-568` | 解锁 `m_bIsCanRushNpc`、写 `m_BattleRushNpcTime`、循环 `SyncBattleSpanTime`、`OnAllNPCFunc` |
| `SceneServer/SSBattleMgr/SSBattle.cpp` | `:919-920` | 重连路径的两个 Sync |
| `SceneServer/SSBattleMgr/SSBattle_Scene.cpp` | `:135-145` / `:147-161` | `SyncBattleSpanTime` / `SyncBattleDelayTime` |
| `SceneServer/SSBattleMgr/SSHero.cpp` | `:2127-2134` | `SyncCpToCl` 组 `CurCP` 走 `SendMsgToSelfAndOB` |
| `SceneServer/SSBattleMgr/SSCfgMgrExt.cpp` | `:563-570` | `GetSSMapFuncDelayTimeCfg` 的 `eDelay_Solder → mSoldeDelay` |
| `CommonCPlus/Include/FBAll_Const.h` | `:163` | `c_n32DefaultPerCp = 400` |
| `conf/CSBattleMgr/MapConfig/SS_DelayConfig.xml` | `:9-14` | map 1001 `BatmanDelay=15000` |

Java 落点（`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/`）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `service/BattleServiceConsts.java` | `:20` | `DEFAULT_PERSONAL_CP = 400 * 1000` |
| `service/BattleService.java` | `:1108` / `:1109` / `:1132` | `setPersonalCp` / `notifyCurCp` / 开局 delay 广播 |
| `system/BattleReconnectSnapshotService.java` | `:110` / `:124-135` / `:137-147` / `:160-172` | 开局广播 / tick 解锁 / 遍历下发 / 抽出组包 |
| `manager/BattleTickDispatcher.java` | `:36` / `:48` / `:55` / `:111-113` | 持有承载者 + `dispatchRushTimingTick` |
| `manager/BattleSession.java` | `:682-684` | 单行 facade |
| `manager/BattleLifecycleCoordinator.java` | `:103` | IN_PROGRESS tick 编排调用 |
| `di/BattleAssembler.java` | `:286-287` | 传 `reconnectSnapshotService` 给 dispatcher |

交叉引用：对照表 `08-Java迁移代码对照表.md` §36（§33 为 `m_bIsCanRushNpc` 总闸的既有口径）；
索引 `details/00-索引与写作约定.md`「移植结论沉淀（2026-12-06）：change `fix-battle-static-and-economy-sync`」；
主文档 `02-C++战斗状态机与Battle生命周期.md` §17；导航入口 `docs/cppToJava/servers/scene/00-索引.md`。
change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 订正（2026-12-06，change `fix-battle-building-sight-sync`）：#1 箭塔未实例化的定性纠正

> 本节按「只增不改留档」追加，指向并订正本文结论摘要第 7 条、「Java 迁移提示」第 4 条与文末
> 【待确认】第 1 条；上述历史段落文字一律不改、不删，作为上一轮判断的记录保留。
> C++ / 配置 / Unity 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`；本轮行号经 Read 逐段复核。

- **上一轮定性错误**：#1「箭塔未实例化」被记为「客户端 output 资源包缺 `Monsters/Jianta_B` /
  `Altar_B` prefab、服务端 14 条静态建筑与 GOAppear 下发正确、Java 侧无可修项」。用户实证推翻：
  同一个 Unity exe 连 C++ 服务器能正常显示箭塔、连 Java 服务器才不显示 ⇒ 一定是 Java 项目 bug，
  不是客户端资源包问题。
- **真正根因**：Java 侧缺少 C++ `CSSNPC::IfNotNeedSynSight` 门禁，错误下发建筑 GOAppear。
  C++ `SSNPC.cpp:478-493` 的 `CSSNPC::OnAppearInSight` 有 `if (FALSE == IfNotNeedSynSight())`
  门禁才 `SendAppearMsg(cTempUserMap, m_cpsNPCCfg->eOT)`；`SSNPC.cpp:505-509` 定义
  `IfNotNeedSynSight() = IfNPC_Building() && eNPCCateChild != eNPCChild_Summon(20) &&
  != eNPCChild_Summon_End(30)`，`SSNPC.h:50-54` 的 `IfNPC_Building()` 即
  `eNPCCate == eNPCCate_Building(3)`；`SSNPC.cpp:495-503` 的 `OnDisappearInSight` 对建筑直接 return。
  但 `SendHPMPMsg` / `SyncState` / `CheckGUnitNPCICO` 在 `OnAppearInSight` 中**无条件**调用。
- **配置实证**：`conf/CSBattleMgr/MapObjCfg.xml` 每条带 `ReplaceID`
  （`JLTPS001`/`WLTPS001` 箭塔、`JLBYPS001`/`WLBYPS001` 祭坛、`JLZJDPS001`/`WLZJDPS001` 基地）
  ⇒ 客户端建筑由地图场景预置，服务端只按 objguid 同步状态，不下发 GOAppear；
  `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml` 实测 14 个静态建筑 type 全为
  `eNpcType=3`（Building）、`eNpcChildType` ∈ {0,10,11,12,13}，均非 20/30
  ⇒ C++ 门禁对它们**全部命中**。
- **客户端报错链**：`OnNetMsg_NotifyGameObjectAppearCoroutine`
  （`CGLCtrl_GameLogic_MsgHandler.cs:3124-3196`）按 `obj_type_id` 走 `NpcManager.CreateEntityModel`
  → `EntityManager.cs:195-210` 拼 `Monsters/` + `NpcName` → `GameObjectPool.cs:104-124` 报
  `can not find the resourceMonsters/Jianta_B`/`Altar_B`、`Handle Error msgid: 12`；这是客户端被
  Java 错误 GOAppear 引导去动态创建本该场景预置的建筑，而非缺 prefab。
- **本轮修复（Java 落点）**：`UnitCfgConsts` 增 `NPC_CATE_CHILD_SUMMON=20` /
  `NPC_CATE_CHILD_SUMMON_END=30`；`NpcUtils.isNotNeedSynSight(NPC)` 对齐 C++ 判定；
  `SightNotifyService` 增 `isSightSyncSuppressed(GameUnit)`，GOAppear / DisappearInfo 组包跳过抑制单位，
  **保留** HPMP / HeroInfo / SummonLife / State / AltarIcon 快照。
- **交叉引用**：完整语义链见新增 details
  `07-视野系统-建筑NPC视野同步抑制与IfNotNeedSynSight门禁.md`；对照表
  `08-Java迁移代码对照表.md` §37、主文档 `02-C++战斗状态机与Battle生命周期.md` §18、
  索引 `details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md` 的订正追加登记。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。
