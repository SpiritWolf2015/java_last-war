# 02-Battle主循环：静态建筑创建与祭坛兵刷新链

> 沉淀时间：2026-10-27
> 关联 change：openspec/changes/port-ss-static-building-spawn/
> 关联 commit：d09411fb（feat(scene): 静态建筑接入生产流程并修正祭坛兵查表口径）
> 关联文档：details/02-Battle主循环-战斗结束规则与Finish结算链.md（基地判定与 bulidguid）、
> details/06-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md（AddNPC 工厂链与三条刷兵路径）、
> details/09-出兵系统-小兵刷新触发与出生点.md（solderSwitch/altarSwitch/monsterSwitch）、
> details/map-npc-management.md（BattleMapNpcManager 逐函数考古）

---

## 1. 背景与范围

**要解释的问题**：战斗开局时，地图上的**静态建筑（基地 / 箭塔 / 祭坛 / 商店）是谁、在什么时候、按什么 key 创建出来的**；
以及**祭坛兵（玩家在祭坛投放的小兵）上报链为什么依赖这套 key**。

**背景（2026-10-27 Unity 联调实测）**：进战斗后半小时地图上没有任何炮台 / 基地 / 祭坛，也没有小兵。
根因不是配置缺失、不是下发缺失，而是**驱动没接**——Java 的
`BattleMapNpcManager#loadMapConfigNpc()` 在 `src/main` 下**零生产调用点**（唯一调用方是单测）。

**本文覆盖**

- C++ `LoadMapConfigNpc` 的触发时点与 `AddNPC` 的 objGUID 语义
- Java 侧把该触发点接进 `BattleService#bootstrapBattleWorldIfNeeded` 的决策与时序
- 祭坛兵 `ReportStrawSolder -> StrawSolder -> GetGameObjectByGUIDIdx` 链与 Java 的 key 同源问题
- 基地进 `m_BuildingBaseSet`、塔的 AI（`SSAI_Building`）与配置依赖

**本文不覆盖**

- 小兵巡线 AI 本体（见 06-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md）
- 波次推进 / 超级兵 / `SSSolderSev` 时间模型（见 09-出兵系统-小兵刷新触发与出生点.md）
- 战斗结束规则与 `Finish` 结算（见 02-Battle主循环-战斗结束规则与Finish结算链.md）

---

## 2. 结论摘要

1. **C++ 触发点唯一**：`SSBattle.cpp:324`，位于 `CheckLoadingTimeOut` 里「`eSSBS_Loading` 且全员 `bIfLoadComplete`」
   分支之后、**英雄创建循环之前**；实现在 `SSBattle_Scene.cpp:21-33`，遍历 `GetMapObjCfg()` 按 `un32MapID` 匹配后
   `AddNPC(eObjTypeID, un32ObjIdx, cBornPos, cBorDir, n32CampID, 0)`。
2. **C++ 静态建筑的 objGUID 就是配置里的 objIdx**：`AddNPC` 在 `un64ObjIdx >= 1` 时直接 `sObjGUID = un64ObjIdx`
   （`SSBattle.cpp:1428-1432`），只有 `< 1` 才走 `GenerateObjGUID()`。**这就是「祭坛配置口径」与「单位表 key」
   在 C++ 里天然同源的根本原因**——C++ 没有跨域问题，是 Java 引入的。
3. **Java 落点是 bootstrap 而不是 `configureSession`**：`BattleService:1135-1138`（全员 `getLoadComplete()`）
   → `enterInProgress:829` → `bootstrapBattleWorldIfNeeded:865`，该方法已有 `battle.isInProgressInitialized()`
   一次性保护；`configureSession` 在建战时就执行，早于玩家加载完成，与 C++ 时序不一致。
4. **Java 的 GUID 双轨是工程化必需**：内部 `(battleId << 32) | objIdx`（`BattleRuntimeContext#nextStaticNpcObjGuid`），
   对外经 `clientVisibleObjGuid` 还原裸 objIdx。原因是 `UnitRegistry.UNIT_TO_SESSION` 是**进程级全局**反查表，
   裸 objIdx 会让多场同图战斗的基地互相覆盖。
5. **本轮第二处缺口是双轨的次生伤害**：`BattleSpawnSystem#reportAltarStrawSolder` 用协议传来的裸 objIdx
   （`SS_MapObjConfig.xml` 的 ObjIdx，map1001 为 2/3/7/8）直接查 `unitRegistry`，而单位表 key 带 battleId 高位，
   恒 null。改为 `unitRegistry.getUnit(session.nextStaticNpcObjGuid(altarId))` 后与创建端同源。
6. **口径边界（务必记住）**：**祭坛配置查询（含 `AltarBornNpcConfigManager#getConfig`、`altarBornSoldierStates` 的键、
   `setAltarBrokenAboutSuperSolder`）统一用裸 objIdx**；**只有单位表 key 用带 battleId 高位的值**。
   本轮只改了查单位表那一行，其余 71 处 `altarId` 用法不动。
7. **基地集合在 `AddNPC` 末尾收口**：`eNPCChild_BUILD_Base == eNPCCateChild` 时进 `m_BuildingBaseSet`
   （`SSBattle.cpp:1460-1463`）；Java 对应 `BattleMapNpcManager#baseBuildingCampByGuid`，判据
   `NPC#isBaseBuilding()`（`npcCate==3 && npcCateChild==11`）。
8. **野怪刷新驱动本就通**：日志实证（battleId=1793074690286，mapId=1001）已刷出 10 只野怪（units 6→16），
   本轮不动野怪链路。

---

## 3. 关键类与职责

### 3.1 C++ 侧

| 类 / 函数 | 职责 | 位置 |
| --- | --- | --- |
| `CSSBattle::CheckLoadingTimeOut` | Loading 阶段收敛：全员 `bIfLoadComplete` 后调 `LoadMapConfigNpc()`，再进英雄创建循环 | `SSBattle.cpp:305-330` |
| `CSSBattle::LoadMapConfigNpc` | 遍历 `GetMapObjCfg()`，按 `un32MapID` 过滤本图，逐条 `AddNPC` | `SSBattle_Scene.cpp:21-33` |
| `CSSBattle::AddNPC` | NPC 工厂：查 `SNPCCfg` → 定 objGUID → `LoadNPCCfg` → `BeginAction_Free` → `EnterBattle` → 基地进集合 → `LoadPassitiveSkill` | `SSBattle.cpp:1418-1468` |
| `CSSBattle::EnterBattle` | 入世界：落点修正（建筑/柱子不找空位）→ 插入 `m_cGameObjectMap` → `AddGameArray` | `SSBattle_Scene.cpp:35-60` |
| `CSSNPC::LoadNPCCfg` | AI 分型装配：`IfSolider() \|\| (IfWildNPC() && belongAltar>0)` → `CSSAI_Soldier`；`IfNPC_Building()` → `CSSAI_Building`；`IfWildNPC()` → `CSSAI_Wild` | `SSNPC.cpp:113-131` |
| `CSSAI_Building::HeartBeat` | 塔的 AI：无普攻技能直接 return；`LookForEnemy(NULL, 0, FatherHeroGUID>0)` —— 地图塔不打野怪，召唤建筑才打 | `SSAI_Building.cpp:15-33` |
| `CSSBattle::ReportStrawSolder / StrawSolder` | 祭坛兵上报入口：`AskRemoveAbsorbSkill` 后 `GetGameObjectByGUIDIdx(crsAltarIdex)` 取祭坛 | `SSBattle_AskHandler.cpp:194/207` |
| `CSSBattle::OnAllNPCFunc` | 出兵旁路总门：`solderSwitch/altarSwitch/monsterSwitch` 三路，外门是 `m_bIsCanRushNpc` | `SSBattle.cpp:571-585` |
| `CSSBattle::DoAltarBornMonster` | 祭坛刷兵心跳 | `SSBattle_Scene.cpp:363+` |
| `CSSBattle::CheckWildMonsterBorn` | 野怪刷新心跳（本轮确认 Java 侧已通） | `SSBattle_Scene.cpp:245+` |

### 3.2 Java 侧

| 类 / 方法 | 职责 | 位置 |
| --- | --- | --- |
| `BattleService#bootstrapBattleWorldIfNeeded` | C++ `CheckLoadingTimeOut` 后段的等价落点：一次性保护 + 注册 `BattleFinishSink` + **调 `loadMapConfigNpc()`** + 英雄入场 | `battle/service/BattleService.java:862-900`（调用点 `:895`） |
| `BattleMapNpcManager#loadMapConfigNpc` | 对齐 `LoadMapConfigNpc`：读 `MapObjConfigManager#getConfigs(mapId)` → `nextStaticNpcObjGuid` → `createStaticNpc` → `resetPos` → `registerUnit` → 基地登记 | `battle/manager/BattleMapNpcManager.java:183-237` |
| `BattleMapNpcManager#createStaticNpc` | 按 `objTypeId` 建 `NPC`（名字 `static-npc-<objIdx>`，血量等由 `UnitConfigManager.applyTo` 覆盖） | `BattleMapNpcManager.java:272-288` |
| `BattleRuntimeContext#nextStaticNpcObjGuid` | `(battleId << 32) \| objIdx` | `battle/manager/BattleRuntimeContext.java:72-78` |
| `BattleRuntimeContext#staticObjIdxOf / clientVisibleObjGuid` | 还原裸 objIdx / 对外下发口径 | `BattleRuntimeContext.java:80-105` |
| `BattleSession#nextStaticNpcObjGuid` | 与 `BattleMapNpcManager:202` 同源的 public 委托 | `battle/manager/BattleSession.java:2157` |
| `BattleSession#registerUnit` | 线程边界：`gateHelper.guardVoid` 转发到 battle 线程 → `BattleWorldLifecycleService#registerUnit` | `BattleSession.java:1806-1815` |
| `BattleWorldLifecycleService#registerUnit` | `unitConfig.applyTo(unit)`（**npcCate==3 → `objectType=BUILDING`**）→ 注册表 → 视野 `onUnitRegistered` → 挂 AI | `battle/world/BattleWorldLifecycleService.java:56-84` |
| `BattleSpawnSystem#reportAltarStrawSolder` | 祭坛兵上报：英雄校验 → **按 `nextStaticNpcObjGuid(altarId)` 取祭坛** → 敌我校验 → `getConfig(mapId, altarId)`（裸 objIdx）→ 扣吸附 → 记状态 | `battle/system/BattleSpawnSystem.java:127-180`（修正点 `:143`） |
| `VirtualThreadBattleMessageHandler` | 16397 入口，`msg.getIndex()` 即裸 objIdx | `VirtualThreadBattleMessageHandler.java:312-314` |
| `NotifySSGameSwitchHandler` | 收 `SSGameFuncSwitch(16426)`，存 `solderSwitch/monsterSwitch/altarSolderSwitch` —— **当前无消费方**（见第 9 节） | `handler/NotifySSGameSwitchHandler.java:25-49` |

---

## 4. 核心函数与调用链

### 4.1 C++：`LoadMapConfigNpc` 的触发时序

```
CSSBattle::OnHeartBeat
  └─ CheckLoadingTimeOut                       // eSSBS_Loading
       ├─ if (tUTCMilsec - m_tBattleStateTime < c_tLoadTime)
       │     遍历 m_asBattleUserInfo[]，任一 piUser!=NULL 且 !bIfLoadComplete → bIfAllPlayerConnect=false
       ├─ if (!bIfAllPlayerConnect) return;    // 还没齐，本帧不推进
       ├─ LoadMapConfigNpc();                  // SSBattle.cpp:324  ← 静态建筑在这里建
       └─ for i in 0..c_un32MaxUserInBattle    // 英雄创建循环（在静态建筑之后）
```

`LoadMapConfigNpc()`（`SSBattle_Scene.cpp:21-33`）：

```cpp
if (NULL == m_cpsMapCfg) return eEC_NullMapCfg;
const map<UINT32, SMapObjCfg>& mapObjMap = CSSCfgMgr::GetSSCfgInstance().GetMapObjCfg();
for (auto it = mapObjMap.begin(); it != mapObjMap.end(); ++it) {
    const SMapObjCfg &rsObjCfg = it->second;
    if (rsObjCfg.un32MapID == m_cpsMapCfg->un32MapID) {              // 按地图过滤
        CSSGameUnit *pcGO = AddNPC(rsObjCfg.eObjTypeID, rsObjCfg.un32ObjIdx,
                                   rsObjCfg.cBornPos, rsObjCfg.cBorDir,
                                   (EGameObjectCamp)rsObjCfg.n32CampID, 0);
        Assert(pcGO != NULL && "...load static npc(type=%d,id=%d) error" ...);
    }
}
```

要点：

- **遍历的是全量 `MapObjCfg`（`map<UINT32, SMapObjCfg>`，按 mapId 过滤），不是按图索引的表**——
  `un32ObjIdx` 是**全服唯一**的（map1001 用 1..14），因此 C++ 才能直接把它当 objGUID。
- `AddNPC` 的 `altar` 参数传 0（静态建筑不归属祭坛），`summonEndTime` 默认 0（永生）。

### 4.2 C++：`AddNPC` 的 objGUID 与基地收口

```cpp
SGUID_KEY sObjGUID = un64ObjIdx;
if (sObjGUID < 1) sObjGUID = GenerateObjGUID();     // SSBattle.cpp:1428-1432
...
INT32 rn32RetFlag = EnterBattle(pcNPC, crsPos, crsDir);
...
if (eNPCChild_BUILD_Base == pcNPC->GetNPCCfg()->eNPCCateChild)
    m_BuildingBaseSet.insert(pcNPC);                 // SSBattle.cpp:1460-1463
pcNPC->LoadPassitiveSkill();
```

- 静态路径 **objGUID == objIdx**；动态路径才走自增 `GenerateObjGUID()`。
- 基地判定发生在 `EnterBattle` **之后**（要先 `LoadNPCCfg` 才有 `eNPCCateChild`）。

### 4.3 Java：本轮接入后的时序

```
BattleService (外部线程 / heartbeat 线程)
  └─ 全员 getLoadComplete()                  BattleService.java:1135-1138
       └─ enterInProgress                    :829
            └─ bootstrapBattleWorldIfNeeded  :862
                 ├─ if (battle.isInProgressInitialized()) return;   // 一次性保护
                 ├─ battle.setInProgressInitialized(true);          // 先置位，保证并发幂等
                 ├─ session.setBattleFinishSink(...)                // 结束出口（battle-finish-rules）
                 ├─ session.getMapNpcManager().loadMapConfigNpc();  // :895 ← 本轮新增
                 └─ ...英雄 GOAppear / HP / MP / HeroInfo 循环
```

`loadMapConfigNpc()` 内部：

```
getEffectiveMapId() → 失败返回 0 并 error 日志
MapObjConfigManager#getConfigs(mapId) → 空则 info 日志返回 0
for cfg in cfgs:
    objGuid = session.nextStaticNpcObjGuid(cfg.objIdx())       // (battleId<<32)|objIdx
    npc     = createStaticNpc(objGuid, cfg)                    // new NPC(objGuid, objTypeId, ...)
    fixed   = session.resetPos(cfg.bornPos, objGuid, true, true, 8)
    npc.setDirection(cfg.bornDir)
    session.registerUnit(npc)                                  // 内部 gateHelper 转发到 battle 线程
    staticNpcCfgMap.put(cfg.objIdx(), new StaticNpcCfg(...))   // 配置域仍存裸 objIdx
    if (npc.isBaseBuilding()) baseBuildingCampByGuid.put(objGuid, campCode)   // [BASE] registered 日志
```

- **顺序对齐 C++**：静态建筑先于英雄入场。
- **幂等靠 `isInProgressInitialized`**，不是靠 `loadMapConfigNpc` 自身；reenter 也会经过 bootstrap，不会重复创建。
- **不新增线程门禁**：`BattleSession#registerUnit`（:1806-1815）内部已 `gateHelper.guardVoid`，
  从非 battle 线程调用会被自动转发，与同方法里已有的 `session.registerUnit(heroUnit)` 口径一致。

### 4.4 祭坛兵链：C++ → Java

**C++**（`SSBattle_AskHandler.cpp:194/207`）：

```
OnMsgFromGC_ReportStrawSolder
  └─ CSSBattle::ReportStrawSolder(piUser, crsAltarIdex, eOT)
       ├─ piUser == NULL → eEC_NullMasterUser
       ├─ pcHero = piUser->GetHero(); NULL → eEC_NullHero
       └─ StrawSolder(pcHero, crsAltarIdex, eOT)
            ├─ IfNPCCanControlByType(eOT) == false → eEc_InvalidControlNPCType
            ├─ pcHero->AskRemoveAbsorbSkill(eOT) != eNormal → eEc_DelAbsorbICOFailed
            ├─ pUnit = GetGameObjectByGUIDIdx(crsAltarIdex)      ← 直接用 objIdx 当 GUID 查
            └─ ...（NULL → eEC_NullPointer；后续设置祭坛 hold 状态与 icon）
```

同源的其它入口还有机器人行为树 `SSBTreeAct_PutAltarMonster.cpp:21` 与
`Robot/RobotConsole/Player.cpp:377`——**三者传的都是 objIdx**。

**Java**（本轮后）：

```
VirtualThreadBattleMessageHandler:312   msg.getIndex()  → altarId（裸 objIdx）
  └─ BattleSession#reportAltarStrawSolder(...)          :2053（gateHelper 转发）
       └─ BattleSpawnSystem#reportAltarStrawSolder(...) :127
            ├─ hero 校验 / 死亡校验
            ├─ unitRegistry.getUnit(session.nextStaticNpcObjGuid(altarId))   ← 本轮修正（:143）
            ├─ !(instanceof NPC) || !isAltarBuildingForIcon() → false
            ├─ GameObjectCamp.isEnemy(altarNpc.getCamp(), hero.getCamp()) → false（不能给敌方祭坛投兵）
            ├─ session.getAltarBornNpcConfig().getConfig(mapId, altarId)     ← 仍是裸 objIdx
            ├─ removeHeroAbsorbByMonsterType(...)
            ├─ altarBornSoldierStates.compute(altarId, ...)                  ← 键仍是裸 objIdx
            ├─ altarNpc.setHoldNpcState(true, monsterTypeId, heroObjGuid)
            └─ notifyAltarBSIco(altarId, monsterTypeId, ALTAR_ICON_OP_ADD)   ← 对外仍是裸 objIdx
```

**这就是「只改一行」的由来**：整条链只有「查单位表」这一步跨到了带 battleId 高位的域。

### 4.5 野怪刷新（本轮确认已通，未改动）

```
BattleSpawnSystem#tick(nowMillis)
  ├─ WILD_BORN  → processCommonWildMonsterBorn(nowMillis)   // 对齐 CheckWildMonsterBorn
  ├─ GUIDE_BORN → processGuideBornSoldier(nowMillis)
  └─ ALTAR_BORN → processAltarBornSoldier(nowMillis)        // 对齐 DoAltarBornMonster
```

日志实证（`logs/scene-server.log` 2026-10-27，battleId=1793074690286，mapId=1001）：
`BATTLE_TICK` 起始 `units=6`（6 英雄 / 0 建筑），随后野怪刷出 10 只，`units` 6→16。
**故本轮不动野怪链路**。

---

## 5. 算法语义 / 技术细节

### 5.1 GUID 双轨与「为什么要带 battleId 高位」

| 域 | C++ | Java | 取值 |
| --- | --- | --- | --- |
| 单位表 key（静态建筑） | objGUID == objIdx | `unitRegistry` 的 key | `(battleId << 32) \| objIdx`，低 32 位恒 < 2^31 |
| 单位表 key（英雄 / 动态单位 / 召唤物） | `GenerateObjGUID()` = `++m_n64ObjectID`（起始 `MiniBattleObjNum=60`） | 同 | `(battleId << 32) \| (0x80000000 \| seq)`，**必须带 0x80000000** |
| 配置口径（`AltarBornNpcCfg` / `MapBaseConfig` 的 `BaseID`） | objIdx | 同 | 裸 objIdx |
| 对外下发（GOAppear / HPMP / 结算 `bulidguid`） | objIdx | `clientVisibleObjGuid(unit)` | 裸 objIdx（仅 BUILDING 还原，其余原样） |

- **不能用裸 objIdx 当单位表 key**：`UnitRegistry.UNIT_TO_SESSION` 是**进程级全局** `objguid → session` 反查表
  （约 45 处调用：伤害 / AI 选敌 / buff / 技能结算都走它）。多场同图战斗同时进行时，两场战斗的
  「objIdx=1 的基地」会互相覆盖，导致跨战斗串台。
- **低 32 位恒 < 2^31**，与动态单位的 `0x80000000 \| seq` 天然分离，不会撞号。
- 取 objIdx 一律走 `BattleRuntimeContext#staticObjIdxOf(long)`，不要用 `getObjectId()` 直接算。

### 5.1.1 补充（2026-10-27）：英雄 objGuid 段冲突与三域口径修订

> 对应 commit `bbb4cc3e`，属 change `port-ss-static-building-spawn` 的任务 1.5。

**背景**：静态建筑改用 `(battleId << 32) | objIdx` 之后，英雄仍然走
`calcHeroObjGuid(battleId, idx) = (battleId << 32) | (idx + 1)`，**低 32 位落在 1..6**，
与静态建筑的 objIdx 段（map1001 是 1..111）直接重叠。

**现象（日志实证）**：联调日志出现 **6 条** `duplicate objGuid ... previous unit replaced`，
两个基地被英雄顶掉，`units=14` 而不是预期的 20。

**修复**：

- 英雄主路径改走 `session.nextSummonObjGuid()`（`BattleService.java:929`），
  即 `(battleId << 32) | (0x80000000 | seq)`（`BattleRuntimeContext.java:55-59`）；
- 兜底分支 `calcHeroObjGuid` 同样加上 `0x80000000` 标记（`BattleService.java:1089`），
  保证"没有 session（单测 / 退化路径）"时也不会占用小整数段。

**C++ 侧为什么不会撞**（重要，解释差异来源）：C++ 的动态 GUID 是
`virtual UINT64 GenerateObjGUID() { return ++m_n64ObjectID; }`（`SSBattle.h:455`），
而 `m_n64ObjectID` 的初值是 `CSSWorkThreadMgr::GetMiniBattleObjNum()`
（`SSBattle.cpp:45`），取自 `SSKernelCfg.xml` 的 `<MiniBattleObjNum>60</MiniBattleObjNum>`
（`SSWorkThreadMgr.cpp:77`）。也就是说 **C++ 靠"起始偏移 60"让动态 GUID 从 61 开始**，
从而避开 objIdx 的小整数段；`SSGuideBattle.h:79` 还 override 成 `m_ObjIdx += 2`（步进 2）。

Java 侧没有等价的"起始偏移"配置，改用**高位标记 `0x80000000`** 划分段：
静态建筑低 32 位 < 2^31，动态单位低 32 位 >= 2^31，两者天然不重叠，
且不依赖任何"objIdx 上限"的假设（比照抄 `MiniBattleObjNum=60` 更稳——
一旦某张图 objIdx 超过 60，C++ 的原方案本身就会撞）。

**实测校验**：修复后 `units=20`（6 英雄 + 14 静态物件），无 `duplicate objGuid`。

### 5.2 落点修正：C++ 与 Java 的差异（需实测复核）

C++ `EnterBattle`（`SSBattle_Scene.cpp:41-50`）：

```cpp
UINT8 ui8MoveGrpID = pcGO->GetDefalutImpactGruopID();
if (ui8MoveGrpID == SSImpactGruop_Zhuzi || !pcGO->IfNPC_Building()) {
    if (!GetAroundFreePos(crsPos, cFreePos, pcGO, ui8MoveGrpID)) return eEC_InvalidPosition;
} else {
    cFreePos = crsPos;              // 建筑（非柱子）：直接用配置点，不找空位
}
```

Java `loadMapConfigNpc` 目前统一走 `session.resetPos(spawnPos, objGuid, true, true, 8)`，**没有区分建筑**。
配置点本身是合法的，实测未见偏移，但与 C++「建筑原样落点」的语义不完全一致——见第 9 节越界发现。

### 5.3 塔的 AI 与配置依赖（`SSAI_Building.cpp:15-33`）

```cpp
if (NULL == m_pAttackSkill) return eNormal;                       // 没有攻击技能的塔：不开火
if (eNormal == m_pAttackSkill->IfSkillUsable()) {
    // 建筑可能是召唤建筑；召唤建筑打野怪，箭塔不打
    CSSGameUnit* pEnemy = m_pcBuildingGU->LookForEnemy(NULL, 0,
        m_pcMasterGU->GetFatherHeroGUID() > 0 ? TRUE : FALSE);
    ...
}
```

- **塔开不开火完全取决于 `NPCCfg.xml` 有没有普攻技能**，不是 AI 代码有没有实现。
- `LookForEnemy` 的第三个参数 `ifChooseWildMonster`：地图塔 `FatherHeroGUID == 0` → **不打野怪**。
- 选敌特判（`SSNPC.cpp:222-243`）：`eNPCChild_NPC_Per_AtkBuilding` 优先打建筑；
  `eNPCChild_NPC_Per_Bomb` 优先打 `eNPCChild_BUILD_Base`（炸弹兵只认基地）。
- Java 侧 `AIController` 已支持 `BUILDING` 分型（站桩、不巡逻、不追击）与「召唤建筑可锁野怪」的例外。

### 5.4 配置依赖清单

| 配置 | 作用 | 备注 |
| --- | --- | --- |
| `conf/CSBattleMgr/MapObjCfg.xml` | `SMapObjCfg`：mapId / objTypeId / objIdx / bornPos / bornDir / campId | C++ 原件；Java 侧 `map/SS_MapObjConfig.xml`（379 行，map1001 共 14 条静态物件） |
| `conf/CSBattleMgr/NPCCfg.xml` | `SNPCCfg`：`eNPCCate/eNPCCateChild`、普攻技能、被动技能 | 21006/21007 = `Base_A/Base_B`（child=11 基地）；21008 = `Altar_A`（child=10）；21002 = `shop_2`（child=12）。**判定以 NPCCfg 为准，不以 SS_MapObjConfig.xml 文件头注释为准** |
| `conf/CSBattleMgr/MapConfig/SS_MapBaseConfig.xml` | `<BaseID>` / `<WayID>`：基地 objIdx → pathId | 供 `findBasePathId` 反查，见 02-Battle主循环-战斗结束规则与Finish结算链.md |

**日志实证（修复前，2026-10-27）**：`Loaded MapObjConfig: 38 configs across 3 maps`、`Load NPCCfg: total=52`
（与 C++ 原件一致），但 `grep 'loadMapConfigNpc' = 0`、`grep '[BASE] registered' = 0`、`grep 'static-npc' = 0`
→ **数据齐、驱动缺**。

---

## 6. 为什么这样设计

1. **为什么 `LoadMapConfigNpc` 在「全员 loadComplete 之后」而不是建战时**：
   静态建筑要进世界、要进视野、要被 `m_BuildingBaseSet` 收口，这些都要求 `m_cpsMapCfg` 已加载、
   战斗已进入 Playing 语义。C++ 把它放在 Loading 收敛之后，是为了让「客户端加载完成」与
   「世界内容就位」在同一帧发生，避免玩家看到空地图。
2. **为什么 Java 落点选 `bootstrapBattleWorldIfNeeded` 而不是 `BattleSessionRuntimeFactory#configureSession`**：
   `configureSession` 在建战（`CreateBattle`）时执行，**早于玩家加载完成**，与 C++ `eSSBS_Loading` 收敛后
   的时点不一致；而 bootstrap 已经是 Java 侧「全员 loadComplete → IN_PROGRESS」的唯一收口点，
   并且已有 `isInProgressInitialized()` 一次性保护，符合「零新建机制」的迁移原则。
3. **为什么不新增线程门禁**：`BattleSession#registerUnit` 内部已有 `gateHelper.guardVoid`，
   从 bootstrap（非 battle 线程）调用会被自动转发。新增门禁只会制造第二条路径。
4. **为什么 C++ 里没有「objIdx 与 objGUID 不同域」的 bug**：因为 C++ 直接把 objIdx 当 objGUID
   （`SSBattle.cpp:1428-1432`），二者天然同域；**这是 Java 引入双轨后才出现的次生问题**。
5. **为什么祭坛链只改一行**：裸 objIdx 是**配置域**口径（与 `NPCCfg`/`AltarBornNpcCfg`/外部协议一致），
   带高位的值只是**内部单位表**口径。把两处统一成任一侧都会破坏另一侧，因此保持「双侧各自自洽、
   跨界处显式转换」。main 下其余 71 处 `altarId` 用法都在配置域内自洽，不动。

---

## 7. 优点 / 局限 / 坑点

**优点**

- 触发点单一、幂等：一次战斗只建一次，reenter 不会重复。
- 与 C++ 顺序一致（建筑先于英雄），后续「英雄出生点被建筑占住」类的时序问题少。
- 双轨 GUID 让「对外配置口径」与「内部唯一性」都成立，客户端侧无需改。

**局限 / 坑点**

1. **跨界查表是最容易踩的坑**：凡是要从 `unitRegistry` 取静态建筑，必须先 `nextStaticNpcObjGuid(objIdx)`；
   凡是要查配置 / 对外下发，必须用裸 objIdx（`staticObjIdxOf` / `clientVisibleObjGuid`）。
   新增代码时最容易写成「顺手拿 objIdx 查 unitRegistry」。
2. **`loadMapConfigNpc` 返回值被忽略**：bootstrap 里没接返回值，创建失败只体现在日志
   （`loadMapConfigNpc: failed to generate objGuid ...`）。排查时直接 grep `loadMapConfigNpc` 与 `[BASE] registered`。
3. **一次性保护在 bootstrap 上，不在 manager 上**：`loadMapConfigNpc()` 自身**没有**幂等保护，
   若将来有人从别处再调一次，会重复创建（单位表 key 相同会被覆盖，但 `[BASE]` 与 `staticNpcCfgMap` 会重复写）。
4. **`createStaticNpc` 的构造参数是占位值**（5000 血 / 30 / 10 / 4），真实数值由
   `UnitConfigManager#applyTo` 在 `registerUnit` 内覆盖。**不要在构造参数上做数值假设**。
5. **建筑创建后 `objectType` 会从 `NPC` 变成 `BUILDING`**（`npcCate==3`，`UnitConfigManager:405`），
   这会连带改变 AI 分型、站桩、`isAltarBuildingForIcon()`、伤害/受击口径——是「建出来就会打」的原因，
   也是回归面的来源。
6. **`SSFuncSwitch` 三路门控未落地**：见第 9 节。

---

## 8. Java 迁移提示

1. **保持触发点唯一**：静态建筑只应在 bootstrap 里创建；不要在 `configureSession` 或「进战斗即建」
   的位置再加一条（会与 C++ 时序分叉，也会绕过一次性保护）。
2. **跨界查表统一走 `session.nextStaticNpcObjGuid(...)`**，不要在业务代码里手写 `(battleId << 32) | idx`；
   对外下发统一走 `clientVisibleObjGuid` / `staticObjIdxOf`。
3. **判据取自 `NPCCfg.xml` 的 `npcCate/npcCateChild`**，不要相信 `SS_MapObjConfig.xml` 的文件头注释
   （曾把 21002 商店误标为基地）。
4. **新增静态建筑相关逻辑时，先问「我这个值在哪个域」**：单位表域 / 配置域 / 对外域，三者口径不同。
5. **回归抓手**：`StaticBuildingSpawnTest`（创建 14 个静态物件、只登记 2 个基地、败方基地按阵营奇偶）、
   `BattleServiceFinishRulesTest`（bootstrap 会触发 `loadMapConfigNpc`）、
   `AltarBornSoldierSpawnTest`（祭坛按 `nextStaticNpcObjGuid` 注册）、`BattleMapNpcManagerTest`（manager 单测）、
   `BattleFinishRulesServiceTest`（基地判定与结算）。

---

## 9. 【待确认】与越界发现（不在本轮改动范围，仅登记）

1. **`SSFuncSwitch` 三路门控未落地**：`NotifySSGameSwitchHandler`（`SSGameFuncSwitch` 16426）只把
   `solderSwitch / monsterSwitch / altarSolderSwitch` 存成 `volatile` 字段且**无 getter、无任何消费方**；
   C++ `OnAllNPCFunc`（`SSBattle.cpp:571-585`）的三路开关与外门 `m_bIsCanRushNpc`（`:547-551`）在 Java 侧
   没有对应门控。Java 侧的 `battleRushNpcUnlocked / battleRushNpcTimeMillis`
   （`BattleSession.java:237-241`）目前只服务于 `SyncBattleSpanTime` 时间下发（`:1425/:1431`），
   **没有 gate 住 `BattleSpawnSystem#tick`**。语义后果：C++ 关掉 `solderSwitch` 时不会出兵，
   Java 侧无论如何都会出兵。建议另开 change。
2. **`08-Java迁移代码对照表.md`「静态建筑 objGUID / 双轨 GUID」条目下的遗留项①可能已过时**：
   该条目称 `NPC#isAltarBuildingForIcon()` 因 `objectType == BUILDING` 判定而恒 false。
   但 `BattleWorldLifecycleService#registerUnit:66` 会 `unitConfig.applyTo(unit)`，
   `UnitConfigManager#resolveNpcObjectType`（`:401-406`）在 `npcCate == 3` 时把 objectType 设为 `BUILDING`，
   因此静态建筑注册后应满足该判定。**需实测/补测复核后再决定是否删除该遗留项**（本轮不改代码、不改结论）。
3. **建筑落点未按 C++ 分支处理**：C++ 对「建筑且非柱子」直接用配置点（`SSBattle_Scene.cpp:41-50`），
   Java 统一走 `resetPos(..., 8)`。当前实测未见偏移，但语义不完全一致，属 `04-移动系统` 边界。
4. **C++ `AddNPC` 末尾的 `LoadPassitiveSkill()` 未见 Java 对应**：`BattleWorldLifecycleService#registerUnit`
   会 `applyTo` + 挂 `AIController`，但**没有挂载被动技能**。若 `NPCCfg.xml` 给建筑/祭坛配了被动技能，
   Java 侧当前不会生效。属 `05-被动技能` 范围。
5. **`Assert` 语义差异**：C++ `LoadMapConfigNpc` 对 `AddNPC` 返回 NULL 有 `Assert`，Java 只 `continue` + 计数。
   排查「少了几个建筑」时只能靠 `created=N` 与配置条数比对。

---

## 10. 源码定位

**C++（只读原件，绝对路径）**

| 文件 | 位置 | 内容 |
| --- | --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp` | `:305-330` | `CheckLoadingTimeOut` → `LoadMapConfigNpc()`（`:324`） |
| 同上 | `:1418-1468` | `AddNPC`：objGUID=objIdx（`:1428-1432`）、基地进 `m_BuildingBaseSet`（`:1460-1463`）、`LoadPassitiveSkill` |
| 同上 | `:547-551` / `:571-585` | `m_bIsCanRushNpc` 外门 / `OnAllNPCFunc` 三路 `SSFuncSwitch` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp` | `:21-33` | `LoadMapConfigNpc` 本体 |
| 同上 | `:35-60` | `EnterBattle`：建筑/柱子不找空位 |
| 同上 | `:245+` / `:363+` | `CheckWildMonsterBorn` / `DoAltarBornMonster` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Building.cpp` | `:15-33` | 塔：无普攻技能不开火；`FatherHeroGUID>0` 才打野怪 |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.cpp` | `:113-131` / `:222-243` | AI 分型装配 / 选敌特判（AtkBuilding / Bomb） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp` | `:194` / `:207` | `ReportStrawSolder` / `StrawSolder` → `GetGameObjectByGUIDIdx` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBTreeAct_PutAltarMonster.cpp` | `:21` | 机器人投放祭坛兵（同样传 objIdx） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h` | `:455` | `GenerateObjGUID()` = `++m_n64ObjectID`（英雄/动态单位走这里，见 5.1.1） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp` | `:45` / `:1482` | `m_n64ObjectID` 初值 = `GetMiniBattleObjNum()` / 英雄创建取 GUID |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp` | `:32` / `:77` | `m_MiniBattleObjNum` 初值 0 / 读 `SSKernelCfg.xml` 的 `MiniBattleObjNum=60` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGuideBattle.h` | `:79` | Guide 战 override：`GenerateObjGUID(){ m_ObjIdx += 2; return m_ObjIdx; }` |
| `C:/lastWar/Server_2015021/cpp_lastwar/conf/SSKernel/SSKernelCfg.xml` | `:16` | `<MiniBattleObjNum>60</MiniBattleObjNum>`——C++ 避撞靠的是这个起始偏移 |

**Java（`java_last-war`，相对路径）**

| 文件 | 位置 | 内容 |
| --- | --- | --- |
| `scene-server/src/main/java/.../battle/service/BattleService.java` | `:862-900`（调用点 `:895`） | `bootstrapBattleWorldIfNeeded`：一次性保护 + `BattleFinishSink` + `loadMapConfigNpc()` + 英雄入场 |
| `scene-server/src/main/java/.../battle/manager/BattleMapNpcManager.java` | `:183-237` / `:272-288` | `loadMapConfigNpc` / `createStaticNpc` |
| `scene-server/src/main/java/.../battle/manager/BattleRuntimeContext.java` | `:55-105` | `nextStaticNpcObjGuid` / `staticObjIdxOf` / `clientVisibleObjGuid` |
| `scene-server/src/main/java/.../battle/manager/BattleSession.java` | `:1806-1815` / `:2053-2060` / `:2157` | `registerUnit` 门禁 / `reportAltarStrawSolder` facade / `nextStaticNpcObjGuid` 委托 |
| `scene-server/src/main/java/.../battle/system/BattleSpawnSystem.java` | `:63-68` / `:127-180` | `tick` 三段 / `reportAltarStrawSolder`（修正点 `:143`） |
| `scene-server/src/main/java/.../battle/world/BattleWorldLifecycleService.java` | `:56-84` | `applyTo` → 注册表 → 视野 → AI |
| `scene-server/src/main/java/.../config/UnitConfigManager.java` | `:374-406` | `applyTo` / `resolveNpcObjectType`（npcCate 3 → BUILDING） |
| `scene-server/src/main/java/.../handler/NotifySSGameSwitchHandler.java` | `:25-49` | `SSGameFuncSwitch`：字段有、消费无 |
| `scene-server/src/test/java/.../battle/manager/StaticBuildingSpawnTest.java` | 全文 | 本轮新增：14 个静态物件 / 2 个基地 / 败方基地 |
| `scene-server/src/test/java/.../battle/manager/AltarBornSoldierSpawnTest.java` | `:71` / `:122` | 祭坛按 `nextStaticNpcObjGuid` 注册 |
| `scene-server/src/main/java/.../battle/service/BattleService.java` | `:929` / `:1089` | 英雄 GUID：主路径 `session.nextSummonObjGuid()`；兜底 `calcHeroObjGuid` 加 `0x80000000` |
| `scene-server/src/main/java/.../battle/manager/BattleRuntimeContext.java` | `:55-59` | `nextSummonObjGuid()`：`(battleId<<32) \| (0x80000000 \| seq)` |
| `scene-server/src/test/java/.../battle/service/BattleServiceFinishRulesTest.java` | 本轮新增用例 | bootstrap 会触发 `loadMapConfigNpc` |

---

## 11. 2026-10-27 补充澄清：祭坛兵必须玩家上报，「没有小兵」缺的是兵线小兵

> 本节为**追加**，不改动前文任何结论。同日另一个 change `port-ss-solder-wave`
> （commit b733c847）补齐了第三条驱动，细节见
> `details/02-Battle主循环-兵线小兵出兵与SSSolderSev.md`。

### 11.1 澄清的由来

本文第 1 节把「地图上没有小兵」作为一个整体现象来排查，先后修好了静态建筑与祭坛兵两条链。
但修复之后地图上仍然没有小兵 —— 原因是**「小兵」这个词在游戏里至少对应三条互相独立的驱动**，
本文只覆盖了其中两条：

| 驱动 | C++ 入口 | 数据源 | 是否需要玩家输入 |
| --- | --- | --- | --- |
| 静态建筑（基地 / 塔 / 祭坛 / 商店） | `CheckLoadingTimeOut → LoadMapConfigNpc`（`SSBattle.cpp:324`） | `SS_MapObjConfig.xml` | 不需要 |
| **兵线小兵（solder）** | `OnAllNPCFunc → OnBornNPCFunc`（`SSBattle_Func.cpp:77`） | `SS_MapBaseConfig.xml` + `SS_DelayConfig.xml` | **不需要**（纯配置 + 时间驱动） |
| 祭坛兵 | `OnAllNPCFunc → DoAltarBornMonster`（`SSBattle_Scene.cpp:363+`） | `m_AltarBornSolder`（运行时 map） | **需要玩家上报 16397** |

### 11.2 反直觉结论：「没上报就没有祭坛兵」是正确行为

`DoAltarBornMonster` 遍历的是 `m_cpAltarSev->GetCurtAltarInfo()`，也就是
`SSAltarSev.h:26` 的 `std::map<INT32/*altar id*/, CurtAltarBornSolder> m_AltarBornSolder`。
该 map 的**唯一写入点**是 `CSSAltarSev::AddAltarSolderIdx`（`SSAltarSev.cpp:190-213`），
而它的**唯一调用点**是 `SSBattle_AskHandler.cpp:234`，位于 `StrawSolder` 内
（入口 `ReportStrawSolder`，`SSBattle_AskHandler.cpp:194/207`，对应客户端协议 16397）。

因此：

- 玩家（或机器人 `Robot/RobotConsole/Player.cpp:377`、AI 行为树 `SSBTreeAct_PutAltarMonster.cpp:21`）
  **不投放**，`m_AltarBornSolder` 就是空的，`DoAltarBornMonster` 的 `for` 循环一次都不进 ——
  不会刷出任何祭坛兵。
- 这是**设计如此**，不是缺失、不是配置没加载、不是广播没发。排查时不要把它当成缺陷去"修"。

### 11.3 那用户看到的「没有小兵」缺的是什么

缺的是**兵线小兵**这一支（第二条驱动）。它不需要任何玩家输入，只要
`solderSwitch` 开着、`m_bIsCanRushNpc` 置位、CD 到期就会每秒沿四条兵线出兵；
但 Java 侧在 commit b733c847 之前**完全没有** `OnBornNPCFunc` 的对应实现 ——
`BattleSpawnSystem` 只有祭坛兵、野怪、guide 三路，兵线这一路是空的。

排查口径建议（下次遇到「没有小兵」先分清楚是哪一支）：

1. 看日志有没有 `static-npc` / `[BASE] registered` → 判**静态建筑**；
2. 看日志有没有 `born-solder: ... pathId=...` → 判**兵线小兵**（本轮新增的日志）；
3. 看有没有收到 16397 上报 → 判**祭坛兵**（没收到就该没有）。

### 11.4 与本文结论的关系

- 本文第 2 节结论 5/6（祭坛配置查询用裸 objIdx、只有单位表 key 带 battleId 高位）**继续有效**，
  本轮未改动；
- 本轮新增的兵线小兵**不复用**祭坛的 `AltarBornNpcConfigManager.getConfig`，只复用
  `getPathPoints / getPathCamp / getFirstSolderBornDelayMillis`（路径点与延迟属于同一张
  `SS_SoldierWaypoints.xml` / `SS_DelayConfig.xml`，不是祭坛专属）；
- 兵种与波次配置走 `MapBaseConfigManager.SolderBornCfg`，键是 `pathId`
  （`SS_MapBaseConfig.xml` 的 `WayID`），**不是 altarId**，不要与祭坛口径混淆。

## 12. 2026-10-30 补充：双轨 GUID 已废弃，ID 域收敛为单域

- 本文 §5.1 / §5.1.1 记录的「内部 `(battleId << 32) | objIdx`、对外 `clientVisibleObjGuid` 还原」
  双轨方案，已由 openspec change `remove-unit-to-session-global-registry`
  （commits `5394f969` / `611dd2de` / `c11591ef` / `8a1ba882` / `1ba5ec43`，已实施未归档）删除。
  判定依据：该双轨是 **Java 自造机制**——C++ 里单位由 `CSSGameObject` 构造注入 `CSSBattle*`
  （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.h:46/59/86`），
  单位表是 per-battle 的 `m_cGameObjectMap`（`.../SSBattle.h:48/206`），
  既没有进程级全局反查表，也不需要 `battleId` 高位。
- **现状口径**：静态建筑 objguid = 配置 `objIdx`（与本文 §4.2 的 C++ 结论完全一致）；
  动态单位 objguid = battle 内递增序号（起点 `lastwar.battle.mini-battle-obj-num`，默认 112）；
  效果实例 ID = 另一个独立 per-battle INT32；对外下发一律取 `getObjectId()`。
  祭坛兵查表（`BattleSpawnSystem#reportAltarStrawSolder:173` 按 `nextStaticNpcObjGuid(altarId)`）
  不再需要任何跨域转换——本文 §4.4 描述的「跨域转换责任落到每处查表代码」问题随之消失。
- **作废范围**：本文 §2 结论 5/6 中「只有单位表 key 带 `battleId` 高位」与 §5.1.1 的 `0x80000000` 分段
  不再成立；§11.2 / §11.3（祭坛兵必须玩家上报、「没有小兵」缺的是兵线那一支）继续有效。
- 起点取 112 而非 C++ 现网的 60，是**刻意偏离**：C++ 的 60 只覆盖 objIdx ≤ 26，
  1000 图 objIdx 100~111 会与动态计数段相交并持续丢兵。
- 完整口径、C++ 三个 ID 的语义与行号、客户端契约，统一下沉到
  `02-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`（本文不重复展开）。

