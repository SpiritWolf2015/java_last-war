# 02-Battle主循环-战斗结束规则与Finish结算链

> 沉淀时间：2026-10-27
> 触发来源：openspec change `2026-10-27-port-cpp-battle-finish-rules`（已实施并归档）
> C++ 原件目录：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/`（只读）

---

## 1. 背景与范围

联调时进战斗场景**只待 20~30 秒就弹出"战斗结束"**。排查结论不是协议没打通，而是 Java 的结束条件
还是"阶段 D 最小闭环"占位实现：

- `BattleService` 里有一条 `IN_PROGRESS_AUTO_FINISH_MS = 30_000L` 的固定时长超时结算
- `determineWinnerTeamIfAny(...)` 有一条"某方英雄全灭 → 另一方胜"

**这两条 C++ 都没有。** 本轮把 C++ `CSSBattle` 的结束条件全集与 `Finish` 结算链完整考古一遍，
并落为 Java 实现（`battle/finish` 包）。

本文覆盖：

- 三类结束条件的全集与判据（推基地 / 全员离线 / GM·客户端）
- 基地判定的三段门槛（NPC 子类型 → `SS_MapBaseConfig` 的 `BaseID` 命中 → `pathId > 0`）
- `objGUID == objIdx` 这个 C++ 事实，以及 Java 为什么不能照搬、改成双轨
- 全员离线保护窗 + 10s 节流
- `Finish` 的四步结算与两条对外报文（`BattleFinish` / `BroadcastBatteleRes`）

本文不覆盖：

- 引导战 `CSSGuideBattle` 的 guide step 推进（见 `02-Battle主循环-CSSBattle与CSSGuideBattle子类分派.md`）
- `SSToCS.FinishBattle` 之后 Central 侧的落库/任务/成就（见
  `01-消息与线程模型-玩家数据所有权、FinishBattle结算与Central落库链.md`）
- 死亡归因本身（见 `03-伤害结算-击杀与助攻归因链.md`）

---

## 2. 结论摘要

1. **C++ 全库 `Finish(...)` 只有 7 个调用点**（已逐条核对）：
   `SSBattle.cpp:485`（全员离线）、`SSBattle_Func.cpp:327`（推基地）、
   `SSBattleMgr_GCMsg.cpp:295`（`AskQuickBattleEnd`）、`SSBattleMgr_CSGMMsg.cpp:108` 与 `:114`（GM）、
   `SSGuideBattle.cpp:424` 与 `:504`（引导战）。
   按入口归并即三类：**推基地 / 全员离线 / GM·客户端（含引导）**。
2. **没有"全灭即结束"，也没有任何"打满 X 秒结束"**。英雄死亡走复活链路，战斗只会被上面三类事件收场。
   这是本次移植要删掉两条 Java 占位规则的直接依据。
3. **推基地判据是三段串联，缺一不可**：
   ① `IfNPC_Building()`（配置 `eNPCCate == 3`）且 `eNPCCateChild == eNPCChild_BUILD_Base(11)`；
   ② `CheckObjIdIsBaseBuild(mapId, objGUID, pathId)` 命中（在 `m_MapSolderBaseInfoCfg[mapId]`
   里按 `baseBuildIdxCfg == objGUID` 线性反查）；③ `pathId > 0`。
   胜者 = **摧毁者所在阵营** `pcReasonGO->GetCampID()`。
4. **C++ 静态建筑的 objGUID 就是配置的 objIdx**（`AddNPC` 在 `un32ObjIdx >= 1` 时不重新生成 GUID，
   `SSBattle.cpp:1428-1432`）。所以 `CheckObjIdIsBaseBuild` 拿到的 objGUID 即 `SS_MapBaseConfig.xml`
   的 `<BaseID>`（map1001: 1/6，map1002: 15/20）。
5. **Java 不能照搬裸 objIdx**，因为 `UnitRegistry.UNIT_TO_SESSION` 是**进程级全局** objguid→session
   反查表（约 45 处调用）。方案是双轨：内部 `(battleId << 32) | objIdx`，对外下发一律还原成裸 objIdx。
6. **全员离线不是立即结束**：10s 节流（`MaxBattleTimeout`）做一次全员离线判定，全员离线时记
   `m_BattleFinishProtectTime = now + m_BattleFinshProtectTimeSpan`，有人回来清零，超过才
   `Finish(eBattleEnd_Normal, 0)`——**胜者固定为 0（无胜者）**。
   保护时长代码默认 60000（`SSWorkThreadMgr.cpp:24`），但 `conf/SSKernel/SSKernelCfg.xml` 配 **6000**，
   线上生效值是 6000。
7. **`Finish` 四步**：`FinishCallScript()` → `PostMsgToCS_BattleEnd(win)` → 记录 `m_tBattlePlayTime`
   → `SetBattleState(eSSBS_Finished)` → `PostMsgToGC_BattleResult(win)`。
   注意 **收尾广播在状态切换之后**，且 `Finish` 首行有 `if (m_eBattleState == eSSBS_Finished) return`
   的幂等门禁。
8. **结算两条对外报文**：
   - `GSToGC.BattleFinish.bulidguid` = **败方基地的 objGUID**（不是 battleId），
     判据是 `camp % 2 != winCamp % 2`（阵营奇偶），客户端按它查实体播基地爆炸
   - `GSToGC.BroadcastBatteleRes`（MsgId 57 `BroadCurBattleResult`）逐人下发，
     resinfo 全员相同，`ifwin` 按各人阵营循环覆盖

---

## 3. 关键类与职责

### 3.1 C++ 侧

| 类/文件 | 职责 |
| --- | --- |
| `CSSBattle::CheckBattleFinish` (`SSBattle_Func.cpp:314-330`) | 推基地判定，唯一产出 `Finish(eBattleEnd_Normal, 摧毁者阵营)` |
| `CSSBattle::CheckPlayTimeout` (`SSBattle.cpp:442-491`) | 10s 节流 + 全员离线保护窗，产出 `Finish(eBattleEnd_Normal, 0)` |
| `CSSBattle::Finish` (`SSBattle.cpp:635-646`) | 收口：脚本 → 上报 CS → 记时长 → 置 Finished → 广播结果 |
| `CSSBattle::AddNPC` (`SSBattle.cpp:1420-1468`) | 静态 NPC 以 objIdx 作 objGUID；`eNPCChild_BUILD_Base` 的进 `m_BuildingBaseSet` |
| `CSSCfgMgr::CheckObjIdIsBaseBuild` (`SSCfgMgrExt.cpp:633-652`) | `m_MapSolderBaseInfoCfg[mapId]` 里按 `baseBuildIdxCfg` 线性反查 pathId |
| `CSSBattle::PostMsgToGC_BattleResult` (`SSBattle_MsgPoster.cpp:81-95`) | 遍历 `m_BuildingBaseSet` 找败方基地 → `BattleFinish` → 战绩 |
| `CSSBattle::PostMsgToGC_BattleResultHeroInfo` (`SSBattle_MsgPoster.cpp:283-312`) | 逐人下发 `BroadcastBatteleRes` |
| `CSSBattleMgr::OnMsgFromGC_AskQuickBattleEnd` (`SSBattleMgr_GCMsg.cpp:285-295`) | GM/客户端快速结束，胜者 = 发起者英雄阵营 |
| `CSSNPC::BeginAction_Dead` (`SSNPC.cpp:391`) | `CheckBattleFinish` 的唯一调用点 |

### 3.2 Java 侧（本轮新增/改动）

| 类 | 落点 | 职责 |
| --- | --- | --- |
| `battle/finish/BattleFinishRulesService` | `checkBaseDestroyed:62` / `isAllUsersOffline:98` / `checkAllOfflineTimeout(battle, now):124` / `reset():156` | **只判定不执行**：基地判据、全员离线与保护窗状态。**per-battle 实例**（由 `BattleSessionRuntimeFactory:150` 每场 new，见 §10），状态是两个 `long` 字段 `allOfflineDeadlineMillis:43` / `lastOfflineCheckMillis:46`，不再是按 battleId 索引的两个 `ConcurrentHashMap` |
| `battle/finish/BattleFinishSink` | `requestFinish` | 判定层回灌 `BattleService` 的出口接口，避免 `finish` 包反向依赖 service |
| `config/MapBaseConfigManager` | `findBasePathId:58` | 对齐 `m_MapSolderBaseInfoCfg`，读 `CSBattleMgr/MapConfig/SS_MapBaseConfig.xml` |
| `config/BattleFinishProtectConfig` | 默认 `6000` / 节流 `10000` | `lastwar.battle.finish-protect-ms` 可配，非法值回退并 warn |
| `battle/manager/BattleRuntimeContext` | `nextStaticNpcObjGuid:72` / `staticObjIdxOf:82` / `clientVisibleObjGuid:97` | 静态建筑 GUID 双轨：内部带 battleId 高位，对外剥回 objIdx |
| `battle/manager/BattleMapNpcManager` | `baseBuildingCampByGuid:72` / 登记 `:227` / `findLoserBaseObjGuid:255` | 对齐 `m_BuildingBaseSet`：objguid → 阵营 |
| `gameobject/unit/NPC` | `isBaseBuilding:219` | 对齐 `IfNPC_Building() && child == 11`（只看 `npcCate`/`npcCateChild`） |
| `battle/system/BattleUnitEventBridgeService` | `handleNpcDead` | 建筑死亡 → 判定 → `session.requestBattleFinish(...)` |
| `battle/manager/BattleSession` | `setBattleFinishSink:432` / `requestBattleFinish:441` | 只做 facade 单行委托（符合 BattleSession 拆分规则） |
| `battle/service/BattleService` | `handleInProgressPhase:514` / `finishBattleById:539` / `finishBattle:551` / `resolveLoserBaseObjGuid:618` / `broadcastBattleResult:636` | 结束动作执行方：广播 → 上报 CS → 清状态 → `endBattle` |

---

## 4. 核心函数与调用链

### 4.1 推基地（主规则）

```
CSSNPC::BeginAction_Dead              SSNPC.cpp:391
  └─> CSSBattle::CheckBattleFinish    SSBattle_Func.cpp:314
        ├─ IfNPC_Building() && eNPCCateChild == eNPCChild_BUILD_Base(11)   [不满足直接 return]
        ├─ CSSCfgMgr::CheckObjIdIsBaseBuild(mapId, objGUID, pathId)        SSCfgMgrExt.cpp:633
        └─ bFlag && pathId > 0
              ├─ SetCaseDeadReasonInfo(pNPC, pcReasonGO)
              └─ Finish(eBattleEnd_Normal, pcReasonGO->GetCampID())
```

Java 对应：

```
BattleUnitEventBridgeService.handleNpcDead
  └─> BattleFinishRulesService.checkBaseDestroyed     :63
        ├─ npc.isBaseBuilding()                        NPC.java:219
        ├─ BattleRuntimeContext.staticObjIdxOf(...)    :82   （内部 GUID → objIdx）
        ├─ MapBaseConfigManager.findBasePathId(...)    :58   （pathId <= 0 则 warn 并 return 0）
        └─ winnerCamp = killer.getCamp().getCode()
  ├─> BattleMapNpcManager.doNpcBuildDead(npc, killer)
  └─> BattleSession.requestBattleFinish(...)           :441
        └─> BattleFinishSink.requestFinish → BattleService.finishBattleById :539
```

### 4.2 全员离线

```
CSSBattle::OnHeartBeat
  └─> CheckPlayTimeout(tCurUTCMilsec)                 SSBattle.cpp:442
        ├─ m_tLastCheckPlayTimeout 未初始化 → 置位并 return false
        ├─ now - last < MaxBattleTimeout(10s) → return false   ← 节流
        ├─ 遍历 m_asBattleUserInfo[] 找 IfConnect()
        ├─ 有人在线        → m_BattleFinishProtectTime = 0
        ├─ 全员离线且 ==0  → m_BattleFinishProtectTime = now + m_BattleFinshProtectTimeSpan
        └─ 全员离线且 now > deadline → Finish(eBattleEnd_Normal, 0)
```

Java 对应：`BattleService.handleInProgressPhase:523/526` → `session.getFinishRules().checkAllOfflineTimeout(battle, now)`（`BattleFinishRulesService:124`）。

### 4.3 GM / 客户端快速结束

```
OnMsgFromGC_AskQuickBattleEnd                        SSBattleMgr_GCMsg.cpp:285
  ├─ pHero = GetUserBattleInfo(m_pMsgUser)->pcHero   （NULL → eEC_HasNoTheHero）
  └─ Finish(eBattleEnd_Guide_AskGoHall, pHero->GetCampID())
```

Java 对应：`VirtualThreadBattleMessageHandler.handleQuickBattleEnd:513`
→ `resolveHeroCamp(...)` → `BattleService.finishBattleById(..., "quickBattleEnd")`。

### 4.4 Finish 结算链

```
CSSBattle::Finish(ebe, n32WinCampID)                 SSBattle.cpp:635
  ├─ if (m_eBattleState == eSSBS_Finished) return eNormal;   ← 幂等
  ├─ FinishCallScript()
  ├─ PostMsgToCS_BattleEnd(n32WinCampID)             → SSToCS.FinishBattle（带每用户战绩）
  ├─ m_tBattlePlayTime = GetUTCMiliSecond() - m_tBattleStateTime
  ├─ SetBattleState(eSSBS_Finished)
  └─ PostMsgToGC_BattleResult(n32WinCampID)          SSBattle_MsgPoster.cpp:81
        ├─ 遍历 m_BuildingBaseSet：camp % 2 != winCamp % 2 → set_bulidguid(objGUID)
        ├─ BroadMsgToGC(BattleFinish)
        ├─ PostMsgToGC_BattleResultHeroInfo(win)      :283
        └─ GetBattleEndLog(win)
```

Java 对应：`BattleService.finishBattle:551` 的顺序为
`broadcastBattleStateChange(FINISHED)` → `BattleFinish(bulidguid=resolveLoserBaseObjGuid)`
→ `broadcastBattleResult` → OB 单播 → `reportFinishBattleToCentral` → `finishRules.reset()`（`BattleService:600/601`）
→ `endBattle`。

---

## 5. 技术细节

### 5.1 基地判据为什么是三段

| 段 | C++ | 为什么要 |
| --- | --- | --- |
| ① 子类型 | `IfNPC_Building() && eNPCCateChild == 11` | 建筑里还有商店(child=12)/箭塔(child=13)/祭坛(child=10) |
| ② BaseID 命中 | `CheckObjIdIsBaseBuild` 线性反查 `baseBuildIdxCfg` | 子类型是"这一类 NPC"，还要确认**这张图**把它登记成了基地 |
| ③ `pathId > 0` | `pathId` 由 `<WayID>` 回填 | pathId 同时是兵线索引；为 0 说明该基地没挂在任何兵线上，推掉它不该结束战斗 |

**坑点（已实测确认）**：`conf/CSBattleMgr/NPCCfg.xml` 里 21002 的 `eNpcType` 也是 3（`shop_2`，child=12）。
只判 `npcCate == 3` 会把商店判成基地。这也是为什么 Java 的 `isBaseBuilding()` 必须带 `npcCateChild == 11`。

已核对的 NPC 子类型事实（`NPCCfg.xml` 原件）：

| objTypeId | szNOStr | eNpcType | eNpcChildType |
| --- | --- | --- | --- |
| 21002 | `shop_2` | 3 | 12 |
| 21006 | `Base_A` | 3 | **11** |
| 21007 | `Base_B` | 3 | **11** |
| 21008 | `Altar_A` | 3 | 10 |

> 注：Java 侧 `scene-server/src/main/resources/map/SS_MapObjConfig.xml` 的早期文件头注释把
> 21002 写成基地、21006/21007 写成祭坛，与原件相反，本轮已修正。**判定永远不要以该文件注释为准。**

### 5.2 `objGUID == objIdx` 与 Java 的双轨方案

C++ `AddNPC`（`SSBattle.cpp:1428-1432`）：

```cpp
SGUID_KEY sObjGUID = un64ObjIdx;
if (sObjGUID < 1) { sObjGUID = GenerateObjGUID(); }
```

即静态 NPC 直接用 objIdx 当 GUID；只有 `objIdx < 1`（动态召唤）才生成新 GUID。
后果：`CheckObjIdIsBaseBuild` 与 `m_BuildingBaseSet` 里存的都是裸 objIdx（1/6/15/20…）。

Java 若照搬裸 objIdx 会撞 `UnitRegistry.UNIT_TO_SESSION`——它是进程级全局反查表，
两场同图战斗的基地 objIdx 相同会互相覆盖 → 跨战斗串台。故取双轨：

- 内部索引：`(battleId << 32) | objIdx`（`BattleRuntimeContext.nextStaticNpcObjGuid:72`），
  取 objIdx 一律走 `staticObjIdxOf`（低 32 位掩码）
- 对外下发：`BattleRuntimeContext.clientVisibleObjGuid(unit):97`——
  `objectType == BUILDING` 时剥成裸 objIdx，其余单位原样

**为什么对外必须剥**：客户端建筑实体是按本地配置建的，GUID 恒等于 objIdx
（`JxBlGame.cs:286-289`，场景子物体名即 objIdx）；`BattleFinish.bulidguid` 用它查实体播基地爆炸
（`PlayState.cs:203-227`）；`BroadcastBuildingDestory.buildingguid` 查不到会整条丢弃
（`CGLCtrl_GameLogic_MsgHandler.cs:2606-2610`）。下发带高位的值会让客户端**再建一份建筑**（双模型/双血条）。

**当前覆盖的对外出口**：`SightNotifyService:181/215/539`、`ActionStateSyncSystem:96/166/185/203`、
`BattleUnitEventBridgeService:149/160`（HP/MP Change）、`BattleService.resolveLoserBaseObjGuid:618`。

**注意**：内部路由参数（如 `session.sendMsgToAllWatcher(objGuid, ...)` 的第一个参数）仍用内部 GUID，
不参与转换——从 `BattleUnitEventBridgeService` 的 HP/MP 同步可以看到
"消息体里放 clientVisible，路由参数放内部 GUID"的对比。

### 5.3 保护窗与节流的两个数字

| 量 | C++ | Java |
| --- | --- | --- |
| 保护时长 | `m_BattleFinshProtectTimeSpan`：代码默认 60000（`SSWorkThreadMgr.cpp:24`），`conf/SSKernel/SSKernelCfg.xml` 配 **6000**（线上生效） | `lastwar.battle.finish-protect-ms`，默认 **6000** |
| 离线检查节流 | `MaxBattleTimeout = 10 * 1000`（`SSBattle.cpp:442`） | `BattleFinishProtectConfig.DEFAULT_OFFLINE_CHECK_INTERVAL_MS = 10_000` |

两个数字叠加的实际语义：**全员离线后最快约 6s 判超时，但判定本身每 10s 才跑一次**，
所以从最后一人掉线到战斗结束，实际墙钟可能到 10~16s 量级。这是照抄原件的结果，不是 bug。

另一个照抄的边界：`CheckPlayTimeout` 首次调用时 `m_tLastCheckPlayTimeout == 0` 会**直接置位并 return false**，
即第一次心跳永远不做离线判定。Java 的 `checkAllOfflineTimeout:124` 同样用 `lastOfflineCheckMillis == 0` 分支复刻了这一点（per-battle 化前是 `lastCheck == null`，语义一致）。

### 5.4 结算报文字段

`BattleFinish`（`SSBattle_MsgPoster.cpp:81-95`）：

- `bulidguid` = 第一个满足 `camp % 2 != winCamp % 2` 的基地 objGUID；找不到就不 set（Java 填 0）
- **阵营奇偶**是关键：不是 `camp != winCamp`

`BroadcastBatteleRes`（`SSBattle_MsgPoster.cpp:283-312`，MsgId 57）：

- resinfo 循环遍历 `m_asBattleUserInfo[]`（空座位 `IfNoGameUnit()` 跳过）
- 字段：`nickname` / `camgpid`(`un16GrpID`) / `curlevel` / `objguid` / `killtimes` /
  `deadtimes` / `asstimes` / `totalcp` / `lasthit` / `heroid`
- **第二个循环**再逐人 `set_ifwin(winCamp == un16GrpID)` 并**逐人单播**——
  即 resinfo 全员相同，`ifwin` 是各自的。Java `broadcastBattleResult:636` 复刻了这个两段式结构

---

## 6. 为什么这样设计

1. **结束条件只认"推基地"**：MOBA 的核心目标是拆家，英雄死亡有复活链路，所以"全灭"不构成结束条件。
   把结束条件收敛到极少数事件，可以让"战斗何时收场"在任何时刻都可预测。
2. **基地判定要过配置索引（`CheckObjIdIsBaseBuild`）而不是只看 NPC 类型**：
   同一份 NPC 配置会被多张图复用，"是不是基地"是**地图级**事实。这也让地图设计者能决定
   "这张图的这个建筑算不算基地、挂在几条兵线上"。
3. **objGUID 复用 objIdx**：静态建筑在战斗开始前就由地图配置确定，客户端手里已经有同样的表，
   用 objIdx 作 GUID 可以省掉一层"服务器 GUID ↔ 客户端实体"的映射，客户端直接按 objIdx 建实体。
4. **全员离线要保护窗**：断线可能是网络抖动/切后台，立即判负不可接受；但也不能无限等，
   所以给一个可配的保护窗。胜者传 0 表示"无人获胜"，与"被推掉基地"区分开，供 CS 侧结算区分。
5. **离线判定 10s 一次**：全员离线要遍历座位表，而它又是最不紧急的判定；1s 心跳 + 10s 判定
   是典型的"高频驱动 + 低频重判定"节流。
6. **`Finish` 先上报 CS 再广播 GC**：结果先落到 CS（持久化）再通知客户端，避免客户端弹出结算
   而服务端结果没落库。

---

## 7. 优点 / 局限 / 坑点

**优点**

- 结束条件全集极小（7 个调用点 / 3 类入口），可枚举、可审计，迁移时容易确认"没有漏规则"。
- 基地判据完全配置驱动，不改代码即可调地图。
- `Finish` 自带幂等门禁，重复触发安全。

**局限 / 坑点**

- **`m_BuildingBaseSet` 是 `set<CSSGameUnit*>` 且从不移除**：基地被推掉后指针仍在集合里。
  C++ 靠"战斗马上结束"掩盖了这个问题；Java 侧 `baseBuildingCampByGuid` 也是只登记不移除，
  语义一致，但若将来做"多基地/基地可重建"要重新审视。
- **`CheckObjIdIsBaseBuild` 是线性遍历**：同一 mapId 内 pathId 数量少（几条兵线），可以接受；
  Java 用 `TreeMap` 按 pathId 升序，遇到同一 BaseID 挂多条 WayID（如 map1001 的 WayID 2 与 4
  都是 BaseID=1）时取**最小 pathId**，与 C++ `std::map` 有序语义一致。
- **`m_BattleFinshProtectTimeSpan` 的默认值和配置文件值不一致**（60000 vs 6000）：
  只看代码默认值会得出错误结论。**必须以 `conf/SSKernel/SSKernelCfg.xml` 为准。**
- **`objGUID == objIdx` 这条隐式契约很脆**：任何"给静态 NPC 换个 GUID 生成方式"的改动
  都会同时打断基地判定、`AltarBornNpcCfg` 反查（键是 AltarID=objIdx）和客户端实体匹配。
- **C++ `PostMsgToGC_BattleResultHeroInfo` 里 `ifwin` 是循环覆盖同一条消息**：
  写法上是"先 set 再发"，若将来改成一次 `BroadMsgToGC` 会让所有人拿到最后一个人的 ifwin。

**本轮实际踩到的坑（记录）**

- Java 原本 `BattleFinish.bulidguid` 填的是 `battleId`，客户端按它查实体必然查不到 → 不播基地爆炸。
- Java 原本静态 NPC 用 `nextSummonObjGuid()` 自增 GUID，导致①基地判定永远不命中、
  ②`doNpcBuildDead()` 拿 `(int) objectId` 当 altarId 查表永远查不中（推祭坛→超级兵链是死的）。
  改回 objIdx 后两条链同时恢复（C++ `SSBattle_Func.cpp:60-61` 同样是 UINT64→INT32 截断）。

---

## 8. Java 迁移提示

### 8.1 必须保住的语义

- 结束条件**只有**三类；`BattleService` 中已删除 `IN_PROGRESS_AUTO_FINISH_MS` 与
  `determineWinnerTeamIfAny`，**不要再加回任何兜底**（兜底会掩盖基地规则没生效的事实，
  让联调时"看起来能收场"）。
- 推基地胜者 = **摧毁者阵营**；全员离线胜者 = **0**。
- 对外 GUID 一律走 `BattleRuntimeContext.clientVisibleObjGuid(...)`；内部索引一律走
  `nextStaticNpcObjGuid(objIdx)` / `staticObjIdxOf(guid)`，**不要直接 `(int) getObjectId()`**
  （除非是在复刻 C++ 的 UINT64→INT32 截断语义）。
- 保护窗 + 10s 节流 + "首次心跳不做判定"三个边界都要保留。

### 8.2 遗留项（本次未做，需单开 change）

1. ~~**`NPC#isAltarBuildingForIcon()` 判据仍不一致**~~ —— **2026-10-27 复核：该条目不成立，已作废。**
   静态建筑注册时 `UnitConfigManager#applyTo`（:393-395）会经 `resolveNpcObjectType` 在 `npcCate == 3` 时
   把 objectType 置为 `BUILDING`，因此 `isAltarBuildingForIcon()` 在真实链路上有效
   （`AltarBornSoldierSpawnTest` 全程依赖它并通过）。此前「恒 false」的判断来自「建筑根本没被创建」这一现象，
   不是判定本身的问题。仍保留的偏差：它比 C++ `IfNPC_Building()` 多了一层 objectType 判定，
   在 `applyTo` 未执行（配置缺失）时会静默 false —— 属可接受的防御，不单开 change。
2. **`GSToGC.BroadcastBuildingDestory` 尚未实现**：全仓只有 `common/src/main/proto/GSToGC.proto` 与
   生成代码，无 Java 生产调用方。新增时 `buildingguid` 走 `clientVisibleObjGuid`，`killer_guid` 不转（英雄）。
3. **CS / SS 各有一份完整 struct 偏移表**（`CsCfgCodecs` ↔ `UnitConfigManager.parseHeroCfg/parseNpcCfg`，
   含 `HERO_CFG_SIZE=392` / `NPC_CFG_SIZE=464`），无编译期或测试约束，建议提到 common 共享。
4. **`allowGuideBuildingBeHurt(long)` 整条链零生产调用方**（`EnhancedBattleSessionManager` →
   `BattleSession` → `BattleHurtRuleService` → `GuideBattleEventRule.hurtableBuildingGuids`），
   C++ 无对应原件（`SSGuideBattle.cpp:85-113` 只按 typeId+child 匹配），属死代码。

### 8.3 【待确认】

1. **`AskQuickBattleEnd(16412)` 目前没有路由入口**。`VirtualThreadBattleMessageHandler.handleQuickBattleEnd:513`
   已实现，但全仓 `scene-server/src` 内除该方法自身外没有任何 `AskQuickBattleEnd` / `16412` 的引用，
   `VirtualThreadBattleMessageProcessor` 与 `ReportGCMsgHandler` 都没有对应分支——
   即**该 GM 入口当前不可达**。归档 change 的 tasks 3.3 记为已完成，与代码现状存在出入，
   需要主 agent 确认是"路由另开 change"还是漏挂。
2. **`eBattleEnd_Guide` / `eBattleEnd_Guide_AskGoHall` 在 Java 侧没有对应枚举**：
   Java `finishBattle(..., reason)` 只用字符串 reason 区分，未映射 C++ 的 `EBattleEndType`。
   若 CS 侧结算要按结束类型区分（引导战 vs 正常 vs 全员离线），需要补枚举并在
   `SSToCS.FinishBattle` 里带上。
3. **`SetCaseDeadReasonInfo(pNPC, pcReasonGO)`** 的 C++ 语义（死亡原因上报/日志）本轮未移植，
   Java `checkBaseDestroyed` 只做了 warn 日志。是否影响战绩统计待确认。

---

## 9. 源码定位

### C++（`C:/lastWar/Server_2015021/cpp_lastwar/`，只读）

| 关注点 | 位置 |
| --- | --- |
| 推基地判定 | `SceneServer/SSBattleMgr/SSBattle_Func.cpp:314-330`（声明 `SSBattle.h:252`） |
| 判定调用点 | `SceneServer/SSBattleMgr/SSNPC.cpp:391` |
| 全员离线 + 10s 节流 | `SceneServer/SSBattleMgr/SSBattle.cpp:442-491`（`MaxBattleTimeout` 在 `:442`） |
| `Finish` 四步 | `SceneServer/SSBattleMgr/SSBattle.cpp:635-646` |
| 静态 NPC GUID = objIdx | `SceneServer/SSBattleMgr/SSBattle.cpp:1428-1432` |
| 基地集合登记 | `SceneServer/SSBattleMgr/SSBattle.cpp:1460-1463` |
| 基地索引反查 | `SceneServer/SSBattleMgr/SSCfgMgrExt.cpp:633-652`（声明 `SSCfgMgr.h:334`） |
| `BattleFinish.bulidguid` | `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:81-95` |
| 战绩广播 | `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:283-312` |
| GM 快速结束 | `SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp:285-295` |
| GM / 引导其它入口 | `SSBattleMgr_CSGMMsg.cpp:108,114`；`SSGuideBattle.cpp:424,504` |
| 保护时长配置 | `conf/SSKernel/SSKernelCfg.xml`（`BattleFinshProtectTimeSpan=6000`）；默认值 `SSWorkThreadMgr.cpp:24` |
| 基地↔兵线配置 | `conf/CSBattleMgr/MapConfig/SS_MapBaseConfig.xml`（`BaseID` / `WayID`） |
| NPC 子类型原件 | `conf/CSBattleMgr/NPCCfg.xml`（21006/21007 = Base_A/B，child=11） |

### Java（`java_last-war`）

| 关注点 | 位置 |
| --- | --- |
| 结束规则判定（per-battle 实例） | `scene-server/.../battle/finish/BattleFinishRulesService.java:62/98/124/156`；由 `battle/manager/BattleSessionRuntimeFactory.java:150` 每场 new |
| 判定→执行出口 | `scene-server/.../battle/finish/BattleFinishSink.java` |
| 基地索引 | `scene-server/.../config/MapBaseConfigManager.java:58` |
| 保护窗配置 | `scene-server/.../config/BattleFinishProtectConfig.java:29/32` |
| GUID 双轨 | `scene-server/.../battle/manager/BattleRuntimeContext.java:72/82/97` |
| 基地集合 | `scene-server/.../battle/manager/BattleMapNpcManager.java:72/227/255` |
| 基地判据 | `scene-server/.../gameobject/unit/NPC.java:219` |
| 死亡事件接线 | `scene-server/.../battle/system/BattleUnitEventBridgeService.java`（`handleNpcDead`） |
| 结束执行 | `scene-server/.../battle/service/BattleService.java:514/539/551/618/636` |
| GM 入口 | `scene-server/.../battle/handler/VirtualThreadBattleMessageHandler.java:513`（**路由缺失，见 8.3**） |
| 回归测试 | `scene-server/src/test/.../battle/finish/BattleFinishRulesServiceTest.java`、`.../battle/service/BattleServiceFinishRulesTest.java`、`.../gameobject/unit/NpcBaseBuildingTest.java` |

### 参考归档

- `openspec/changes/archive/2026-10-27-port-cpp-battle-finish-rules/`（`proposal.md` / `design.md` / `tasks.md` / `specs/battle-finish-rules/spec.md`）
- `openspec/changes/archive/2026-11-02-make-battle-services-per-session/`（`proposal.md` / `tasks.md` / `specs/battle-thread-ownership/spec.md`）：本类由单例改为 per-battle 实例，详见 §10。

## 10. 补充（2026-11-02）：`BattleFinishRulesService` 改为 per-battle 实例

> 归属 change：`openspec/changes/archive/2026-11-02-make-battle-services-per-session`（已实施并归档）。
> 本轮**只改实例化方式，判定语义未变**：推基地 / 全员离线 / GM·客户端三类结束条件不变，
> 保护窗 + 10s 节流 +「首次心跳不判定」三个边界也不变（见 §5.3）。

### 10.1 改了什么

| 项 | 改造前（Spring 单例） | 改造后（per-battle 实例） |
|---|---|---|
| 实例归属 | `@Component` 单例，所有战斗共用同一实例 | `BattleSessionRuntimeFactory:150` 每场 `new BattleFinishRulesService(mapBaseConfig, protectConfig)` |
| 全员离线 deadline | `ConcurrentHashMap<Long,Long> allOfflineDeadlineByBattle`（key = battleId） | `long allOfflineDeadlineMillis`（:43） |
| 上次检查时刻 | `ConcurrentHashMap<Long,Long> lastOfflineCheckByBattle`（key = battleId） | `long lastOfflineCheckMillis`（:46，`0` 表示尚未检查过） |
| 超时判定签名 | `checkAllOfflineTimeout(battleId, battle, now)` | `checkAllOfflineTimeout(BattleInfo battle, long now)`（:124） |
| 收尾清理 | `clear(battleId)`（依赖调用方记得调用，漏调用即跨战斗残留） | 无参 `reset()`（:156）；`BattleService.finishBattle:600/601` 走 `session.getFinishRules().reset()`，session 生命周期结束即自动释放 |

一句话：**这两个状态本来就是「这一场战斗」的属性，用 battleId 去索引它们，等于把 per-battle 状态硬塞进全局表。**

### 10.2 C++ 依据（行号均为 `grep -n` 实测）

C++ 里这两个量是 `CSSBattle` 的**成员字段**，不是任何全局表：

- `TIME_MILSEC m_BattleFinishProtectTime;`
  （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h:202`，构造初始化 `SSBattle.cpp:38`）；
- `TIME_MILSEC m_tLastCheckPlayTimeout;`
  （`SSBattle.h:201`，构造初始化 `SSBattle.cpp:37`）；
- 判定体 `CSSBattle::CheckPlayTimeout`（`SSBattle.cpp:426-472`）：首次调用只记时间戳并返回 false（:428-431）
  → `MaxBattleTimeout = 10 * 1000` 节流（常量在 :424 定义、:434 使用）
  → 有人在线则 `m_BattleFinishProtectTime = 0`（:455）
  → 全员离线才置 `now + CSSWorkThreadMgr::GetInstance().m_BattleFinshProtectTimeSpan`（:458-460）
  → 超时 `Finish(eBattleEnd_Normal, 0)`（:467）。

Java 的两个 `long` 字段与这三个分支一一对应，且不再需要「按 battleId 索引 + 手工 `clear(battleId)`」这层外挂生命周期——
`CSSBattle` 析构即释放，Java 侧 `BattleSession` 结束即释放。

### 10.3 行号勘误（本文既有引用的实测修正）

| 既有引用 | 实测 | 说明 |
|---|---|---|
| `SSBattle.cpp:442-491`（§3.1、§9 C++ 表、类 Javadoc） | **`SSBattle.cpp:426-472`** | `CheckPlayTimeout` 的函数体范围 |
| `MaxBattleTimeout` 在 `SSBattle.cpp:442` | **`SSBattle.cpp:424`** | 常量定义在函数之外、紧邻其上 |
| `Finish(...)` 调用点 `SSBattle.cpp:485` | **`SSBattle.cpp:467`** | `CheckPlayTimeout` 内的那处 `Finish(eBattleEnd_Normal, 0)` |

勘误只影响行号，不影响任何语义结论；`SSBattle.cpp:635-646`（`CSSBattle::Finish` 定义）实测无误。
`08-Java迁移代码对照表.md` §2.1 沿用了同一组旧行号，见其第 20 节的同一条勘误。

### 10.4 迁移提示

- 新增战斗内状态时先问「它属不属于这一场战斗」：属于就放进 per-battle 实例的普通字段 / 普通集合，
  **不要**为了「多场战斗可能并发」改用 `ConcurrentHashMap`——那只是把错误的作用域藏起来，
  并发容器是单例 misuse 的遮羞布（完整审计见 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 第 11 节）。
- 判定层保持「只判定不执行」：本类仍不碰广播 / 上报 / 收尾；
  `BattleSession` 只提供 `getFinishRules()` / `setFinishRules(...)` 存取器（:384 / :388），
  执行仍在 `BattleService`，符合 `.codebuddy/rules/BattleSession拆分开发规则.md`。

