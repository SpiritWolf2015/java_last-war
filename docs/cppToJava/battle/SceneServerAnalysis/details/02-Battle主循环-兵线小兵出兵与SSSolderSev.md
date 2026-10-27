# 02-Battle主循环：兵线小兵出兵与 SSSolderSev（OnBornNPCFunc 移植记录）

> 沉淀时间：2026-10-27
> 关联 change：`openspec/changes/port-ss-solder-wave/`（本轮未归档，4.3 Unity 联调未完成）
> 关联 commit：b733c847（feat(scene): port C++ OnBornNPCFunc 兵线小兵出兵）
> 关联文档：`details/09-出兵系统-小兵刷新触发与出生点.md`（C++ 考古主稿，**本文是它的落地记录**）、
> `details/02-Battle主循环-静态建筑创建与祭坛兵刷新链.md`（祭坛兵为何必须玩家上报）、
> `details/06-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md`（出兵后由谁接管 AI）、
> `details/map-npc-management.md`（BattleSpawnSystem 逐函数考古）
> 行号基于本机 C++ 原件 `C:/lastWar/Server_2015021/cpp_lastwar`（只读，GBK+CRLF）

---

## 1. 背景与范围

**要解释的问题**：战斗进入 Playing 后**沿兵线自动刷新的一波波小兵（兵线小兵 / solder）**是怎么被驱动出来的，
C++ 的 `OnBornNPCFunc + SSSolderSev` 语义是什么，Java 侧落在哪里，本轮移植做了哪四个实现决策。

**为什么要单独成篇**：2026-10-27 Unity 联调「地图上没有小兵」时，先前的排查集中在**静态建筑**与**祭坛兵**
两条链（见 `02-Battle主循环-静态建筑创建与祭坛兵刷新链.md`）。修完这两条后仍然没有小兵，才定位到
**第三条链根本没接**——`OnBornNPCFunc` 在 Java 侧零生产调用点。也就是说「没有小兵」这个现象背后是
**三个互相独立的驱动**，缺任何一个都会表现出同样的空白地图。

**本文覆盖**

- `CSSBattle::OnAllNPCFunc` 三路门控中 `solderSwitch → OnBornNPCFunc` 这一路的完整语义
- `SSSolderSev` 的「绝对 UTC + 单一 CD 标量」时间模型与 `pos/times` 双计数器推进
- `SMapSolderInfoCfg` 全部 13 个配置字段的 C++ → Java 映射
- 本轮 4 个已拍板的实现决策及其依据
- **「祭坛兵必须玩家上报」的反直觉澄清**

**本文不覆盖**

- C++ 考古细节（波次算法逐行、死代码清单、坑点全集）→ 见 `details/09-出兵系统-小兵刷新触发与出生点.md`
- 祭坛兵 `DoAltarBornMonster` 与 16397 上报链 → 见 `details/02-Battle主循环-静态建筑创建与祭坛兵刷新链.md`
- 野怪 `CheckWildMonsterBorn` → 见 `details/09-出兵系统-小兵刷新触发与出生点.md` §4.5
- 小兵出生后的巡线 AI → 见 `details/06-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md`

---

## 2. 结论摘要

1. **兵线小兵与祭坛兵是两条完全独立的驱动**，都挂在 `OnAllNPCFunc` 下但互不相干：
   `solderSwitch → OnBornNPCFunc` 由**配置 + 时间**驱动（不需要任何玩家输入）；
   `altarSwitch → DoAltarBornMonster` 必须先有玩家上报 16397 写入 `m_AltarBornSolder` 才有数据源。
   **「没上报就没有祭坛兵」是正确行为，不是缺陷**；用户看到的「没有小兵」缺的是兵线小兵这一路。
2. **CD 初值 = 建战时 `now + eDelay_Solder`**（map1001 = 15000ms），写在 `InitBattleParamCfg`
   （`SSBattle_Func.cpp:229-231`）；闸门有两道：外门 `m_bIsCanRushNpc`（`SSBattle.cpp:536-551`）
   与内门 `SSSolderSev::CheckBornSolder`（`SSSolderSev.cpp:12-19`）。
3. **真实首兵时刻 = 进入 Playing 之后再等一个 `eDelay_Solder`**，不是建战时刻。Java 用
   `solderRushNpcArmed` 在首次 spawn tick（进入 `IN_PROGRESS`）时重新起算来复刻这一点。
4. **一次 tick 每条兵线只出 1 只**；兵种三级优先级：工程车（`times % SiegeVehicles == 0`）>
   超级兵（`bSuperState`）> 普通兵（`BatmanID[pos]`）。
5. **`m_tNPCNextBornCDMilsec` 是 battle 级单值**，循环里每条 path 都会覆写它 —— 四条兵线的节奏
   实际由**最后一条** path 决定。本轮 Java **1:1 复刻**了该行为（不当作 bug 修）。
6. **兵线小兵不广播 `BornSoler`**：C++ 里 `SendMsgWhenAltarBornSolder` 只有祭坛兵路径的两个调用点，
   Unity 收到 `BornSoler` 会播**祭坛特效**；兵线小兵靠 `AddNPC → 视野广播` 出现（与野怪同源）。
7. **引导战短路**：`CSSGuideBattle` 覆盖了 `OnBornNPCFunc`（`SSGuideBattle.cpp:364`），
   Java 用 `session.supportsGuideBattleSpecialization()` 排除。
8. **配置落在既有 `MapBaseConfigManager` 上，没有新建 Manager**：新增 `SolderBornCfg` record（13 字段），
   复用 `SS_MapBaseConfig.xml` 的同一批 `<info>` 节点，与 C++ `LoadSSMapSolderInfoCfg` 同表同节点。

---

## 3. 关键类与职责

### 3.1 C++ 侧

| 类 / 函数 | 职责 | 位置 |
| --- | --- | --- |
| `CSSBattle::DoPlayHeartBeat` | 主循环。`t - m_tBattleStateTime >= eDelay_Solder` 时置 `m_bIsCanRushNpc`，置位后才调 `OnAllNPCFunc` | `SSBattle.cpp:536-551` |
| `CSSBattle::OnAllNPCFunc` | 出兵总门：`solderSwitch` / `altarSwitch` / `monsterSwitch` 三路分派 | `SSBattle.cpp:571-585`（solder 路在 `:575`） |
| `CSSBattle::OnBornNPCFunc` | **本主题主入口**：闸门 → 取路径/出生配置 → 按 pathId 升序遍历 → 选兵种 → `AddNPC` + `SetOccupyPath` → 推进 pos/times → 回写 CD | `SSBattle_Func.cpp:77-172` |
| `SSSolderSev::CheckBornSolder` | 内门：`CD == 0` 或 `now < CD` 时返回 false | `SSSolderSev.cpp:12-19` |
| `SSSolderSev::SetNPCNextBornCDMisec` | CD 回写：`m_tNPCNextBornCDMilsec = GetUTCMiliSecond() + tcfg` | `SSSolderSev.cpp:21-24` |
| `SSSolderSev::SetAltarBrokenAboutSuperSolder` | 祭坛打爆旁路：`curtBrokenAltarIdx.push_back` → `Comp2Vector` 命中才置 `bSuperState` | `SSSolderSev.cpp:28+` |
| `CSSBattle::InitBattleParamCfg` | 建战时初始化野怪延迟 + **出兵 CD 初值** | `SSBattle_Func.cpp:222-232`（CD 初值 `:229-231`） |
| `CSSBattle::BroadTipsByType(eTips_NPCBorn)` | 首次出兵提示，`m_mapTips` 只插不删 → 一场只播一次 | 调用 `SSBattle_Func.cpp:84` / 定义 `:235` |
| `CSSBattle::SendMsgWhenAltarBornSolder` | **只有祭坛兵用**的 `BornSoler` 广播（注意名字里带 Altar） | `SSBattle_Func.cpp:296`，调用点仅 `SSBattle_Scene.cpp:388` 与 `SSGuideBattle.cpp:466` |
| `CSSBattle::AddNPC` | NPC 工厂；兵线小兵传 `objIdx=0` → 走自增 GUID | `SSBattle.cpp:1418-1468` |
| `CSSGuideBattle::OnBornNPCFunc` | 覆盖基类版本，兵源来自 guide step 消息而非配置表 | `SSGuideBattle.cpp:364` |
| `CSSCfgMgr::LoadSSMapSolderInfoCfg` | 解析 `SS_MapBaseConfig.xml` → `SMapSolderInfoCfg` | `SSCfgMgrExt.cpp:203-270` |
| `CSSCfgMgr::GetSSMapFuncDelayTimeCfg` | `eDelay_Solder` 等延迟查表 | `SSCfgMgrExt.cpp:567+` |

### 3.2 Java 侧（本轮新增 / 改动）

| 类 / 方法 | 职责 | 位置 |
| --- | --- | --- |
| `MapBaseConfigManager.SolderBornCfg`（record） | 13 字段出兵配置，含 `solderIdxAt(pos)` / `superSolderIdxAt(pos)`（越界钳到末位而非抛异常） | `config/MapBaseConfigManager.java:126-165` |
| `MapBaseConfigManager#getSolderBornCfg / listSolderBornCfg / registerSolderBornCfg` | 按 `(mapId, pathId)` 查单条 / 按 pathId 升序列全量 / 运行时注册 | `MapBaseConfigManager.java:169-194` |
| `MapBaseConfigManager#loadDefaults` | 在同一批 `<info>` 节点里再解一份兵线配置（对齐 C++ 同表解析） | `MapBaseConfigManager.java:220-247` |
| `AltarBornNpcConfigManager#getFirstSolderBornDelayMillis / getPathPoints / getPathCamp` | 复用既有祭坛路径表：首兵延迟（`BatmanDelay`）/ 路径点 / 兵线阵营 | `config/AltarBornNpcConfigManager.java:88-115` |
| `BattleSpawnSystem#initSolderBorn` | 对齐 `InitBattleParamCfg`：`solderNextBornCdMillis = now + BatmanDelay` | `battle/system/BattleSpawnSystem.java:245-256` |
| `BattleSpawnSystem#processSolderBorn` | 对齐 `OnBornNPCFunc` 全段（闸门 → 兵种 → 落盘 → 推进 → CD） | `BattleSpawnSystem.java:275-356` |
| `BattleSpawnSystem#spawnSolderNpc` | 复用 `spawnAltarBornNpc` 骨架：`nextSummonObjGuid` → new NPC（阵营取兵线 Camp）→ `setOccupyPath` → `resetPos` → `registerUnit` → `applyOccupyPathMoveIfNeeded` | `BattleSpawnSystem.java:388-428` |
| `BattleSpawnSystem#isSuperSolderUnlocked / compTwoVectors` | 对齐 `SetAltarBrokenAboutSuperSolder` + `Comp2Vector`：已爆祭坛集合与配置集合**排序后逐元素相等**才解锁 | `BattleSpawnSystem.java:431-460` |
| `BattleSpawnSystem#tick` | 新增 tick 段 `SOLDIER_BORN` | `BattleSpawnSystem.java:88` |
| `BattleSession#initSolderBorn` | **纯 facade**（红线：`BattleSession` 只做线程边界 + 装配 + facade），转发到 `spawnSystem` | `battle/manager/BattleSession.java:2082-2084` |
| `BattleSessionRuntimeFactory` | 注入 `MapBaseConfigManager` 并在装配末尾调 `initSolderBorn(effectiveMapId)` | `battle/manager/BattleSessionRuntimeFactory.java:72-80 / :196` |

---

## 4. 核心函数与调用链

### 4.1 C++ 主链

```
工作线程每帧
  └─ CSSBattle::OnHeartBeat(tUTCMilsec, tTickSpan)                    SSBattle.cpp:162
       └─ DoPlayHeartBeat(...)                                        SSBattle.cpp:492（调用点 :173）
            ├─ (536-543) if (!m_bIsCanRushNpc && t - m_tBattleStateTime >= eDelay_Solder)
            │              m_bIsCanRushNpc = TRUE;                    ← 外门（进入 Playing 后再等 15s）
            └─ (550) if (m_bIsCanRushNpc) OnAllNPCFunc(tUTCMilsec)
                 └─ OnAllNPCFunc                                      SSBattle.cpp:571
                      ├─ solderSwitch  → OnBornNPCFunc(t)             ← 本文主题（:575）
                      ├─ altarSwitch   → DoAltarBornMonster(t)
                      └─ monsterSwitch → CheckWildMonsterBorn(t)
```

`OnBornNPCFunc` 内部（`SSBattle_Func.cpp:77-172`）：

```
 1  if (!m_SolderSev->CheckBornSolder(t)) return;                     // :79   内门
 2  BroadTipsByType(eTips_NPCBorn);                                   // :84   全场只播一次
 3  GetSSSolderSearPathPointCfg(mapId, tPathSolderCfg);               // :89   map<pathId, {camp, vecPoint}>
    GetSSSolderBornInfoCfg(mapId, tMapSolderCfg);                     // :90   map<pathId, SMapSolderInfoCfg>
 4  for (itr : tMapSolderCfg)                                         // :93   pathId 升序，每线出 1 只
        curtBornInfo = curtSolderMap[pathId]（缺省 0 / false）         // :99-110
 5     兵种三级优先级                                                  // :113-125
        if (times > 0 && times % charSolderBornTimes == 0) objIdx = chariotSolderIdx, bFlag = true
        else objIdx = bSuperState ? superSolderIdx[pos] : solderIdxCfg[pos]
 6     AddNPC((EObjectType)objIdx, 0, bornPosCfg, bornDirCfg, camp, 0) // :132-134  objIdxArg=0 → 自增 GUID
        if (NULL == pcGO) continue;                                    // :136-141  不推进、不回写 CD
 7     pcGO->SetOccupyPath(tPathSolderCfg.find(pathId)->second.vecPoint) // :144
 8     推进                                                            // :146-169
        if (bFlag) { times = 0; CD = everyTimeSpace; continue; }        // 工程车分支
        pos += 1;
        if (pos >= totalSolderCfg) { CD = solderTimeSpaceCfg; pos = 0; times += 1; }
        else                       { CD = everyTimeSpace; }
```

> 形参名是 `tTickSpan`，实参是**绝对 UTC 毫秒**（`SSBattle.cpp:575` 传 `t`）。命名误导，语义是时间戳。

### 4.2 Java 主链

```
BattleSessionRuntimeFactory（装配期）
  └─ battleSession.initSolderBorn(effectiveMapId)                     BattleSessionRuntimeFactory.java:196
       └─ BattleSpawnSystem#initSolderBorn                            BattleSpawnSystem.java:245
            → solderFirstBornDelayMillis = altarCfg.getFirstSolderBornDelayMillis(mapId)   // BatmanDelay
            → solderNextBornCdMillis = System.currentTimeMillis() + delay

BattleSpawnSystem#tick(nowMillis)                                     BattleSpawnSystem.java:88
  └─ runTickStage("SOLDIER_BORN", nowMillis, () -> processSolderBorn(nowMillis))
       └─ processSolderBorn
            ├─ 首次 tick：solderRushNpcArmed = true；CD 已过期则 now + delay 重算   ← 复刻 m_bIsCanRushNpc
            ├─ CD 未到 → return
            ├─ supportsGuideBattleSpecialization() → return                          ← 复刻 guide 覆盖
            ├─ mapBaseCfg.listSolderBornCfg(mapId)（pathId 升序）
            └─ for (cfg : cfgs)
                 ├─ altarCfgMgr.getPathPoints(mapId, pathId) 为空 → warn + continue
                 ├─ 兵种三分支（chariot / super / normal）
                 ├─ spawnSolderNpc(...) 为 null → error + continue（不推进、不回写 CD）
                 └─ 推进 + setSolderNextBornCdMillis(nowMillis, interval)
```

---

## 5. 技术细节

### 5.1 配置字段映射（`SMapSolderInfoCfg` ↔ `SolderBornCfg`）

C++ 结构：`CommonCPlus/Include/FBAll_Const.h:3270-3305`（`SBornChariotCfg` `:3241`、`SSuperSolderCfg` `:3249`）。
读取：`SSCfgMgrExt.cpp:203-270`，源表 `conf/CSBattleMgr/MapConfig/SS_MapBaseConfig.xml`。

| XML 字段 | C++ 成员 | Java `SolderBornCfg` 字段 |
| --- | --- | --- |
| `WayID` | `map<pathId, ...>` 的 key | `pathId` |
| `BaseID` | `baseBuildIdxCfg` | `baseBuildIdx` |
| `BatmanTotal` | `totalSolderCfg` | `totalSolder` |
| `BatchBatmanInterval` | `solderTimeSpaceCfg`（**波**间隔） | `solderTimeSpaceMillis` |
| `SingleBatmanInterval` | `everyTimeSpace`（**单只**间隔） | `everyTimeSpaceMillis` |
| `SiegeVehicles` | `mChariotSolderCfg.charSolderBornTimes` | `chariotSolderBornTimes` |
| `BatmanID` | `solderIdxCfg[]` | `solderIdx`（`List<Integer>`，逗号分隔） |
| `SiegeVehiclesID` | `mChariotSolderCfg.chariotSolderIdx` | `chariotSolderIdx` |
| `SuperBatmanID` | `mSuperSolderCfg.superSolderIdx[]` | `superSolderIdx` |
| `SuperBatmanAltar` | `mSuperSolderCfg.altarIdx[]` | `superAltarIdx` |
| `SuperBatmanWay` | `mSuperSolderCfg.pathId` | `superSolderPathId` |
| `BatmanOrientation` | `bornDirCfg` | `bornDir`（`Vector3`，逗号分隔） |
| `SoliderBornPoint` | `bornPosCfg` | `bornPos`（`Position`，逗号分隔） |

> C++ 解析里有个易读错的点：局部变量名 `bornPosCfg` 装的其实是 `BatmanOrientation`（朝向），
> 真正的出生点 `SoliderBornPoint` 在更后面。Java 侧命名已纠正为 `bornDir` / `bornPos`。

**map1001 实测值**（`SS_MapBaseConfig.xml`，四条兵线）：

| pathId | BaseID | BatmanID | SiegeVehiclesID | SuperBatmanID | SuperBatmanAltar | SuperBatmanWay |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 6 | 20010,20010,20010,20011 | 20020 | 20016,20016,20016,20017 | 8 | 2 |
| 2 | 1 | 20012,20012,20012,20013 | 20021 | 20018,20018,20018,20019 | 2 | 1 |
| 3 | 6 | 20010,20010,20010,20011 | 20020 | 20016,20016,20016,20017 | 7 | 4 |
| 4 | 1 | 20012,20012,20012,20013 | 20021 | 20018,20018,20018,20019 | 3 | 3 |

四条线均为 `BatmanTotal=4 / SingleBatmanInterval=1000 / BatchBatmanInterval=30000 / SiegeVehicles=4`。
即**每秒出 1 只、每线 4 只一轮、轮间 30s、每 4 波插一辆工程车**；解锁超级兵所需的祭坛 objIdx 是
2 / 3 / 7 / 8（与 `SS_MapObjConfig.xml` map1001 的四个祭坛一致），且**每条线只要求 1 个祭坛**——
这正是 §9 已知偏差在 map1001 上不显现的原因。

### 5.2 CD 模型与首兵时刻

- CD 是**绝对时间戳**不是倒计时：`CheckBornSolder` 判 `CD != 0 && now >= CD`；
  `SetNPCNextBornCDMisec` 内部自取 `GetUTCMiliSecond()`。
- **两道门叠加后的真实首兵时刻 = 进入 Playing + `eDelay_Solder`**：
  - 外门：`m_tBattleStateTime` 在进入 Playing 时重置，要求 `now - m_tBattleStateTime >= 15000`；
  - 内门：CD 初值在建战阶段（`InitBattleParamCfg`，唯一调用点 `SSBattleMgr_CSMsg.cpp:196`）就写成
    `建战时刻 + 15000`。设建战 → 进入 Playing 耗时 X ≥ 0，则外门开于 `建战 + X + 15000`，
    内门开于 `建战 + 15000`，**外门恒晚于内门**——所以 C++ 的首兵永远由外门决定。
- 推论：**若 Java 只在建战时设一次 CD，且 spawn tick 只在 `IN_PROGRESS` 跑，那么加载较慢
  （X > 15000）时会出现「一进 Playing 就立刻出兵」，与 C++ 语义不符**。这是决策 2 要解决的点。

### 5.3 兵种选择的三级优先级

```
if (times > 0 && times % charSolderBornTimes == 0)  → chariotSolderIdx（工程车）
else if (bSuperState)                               → superSolderIdx[pos]（超级兵）
else                                                → solderIdxCfg[pos]（普通兵）
```

- 工程车分支会**把 `times` 归零**（`SSBattle_Func.cpp:148`），即「出完车重新数波」；
  且 `pos` 不动、CD 走单只间隔 → 下一帧仍按同一个 `pos` 继续出普通兵。
- 超级兵一旦解锁（`bSuperState`）就**取代**普通兵，不是插队；`superSolderIdx[pos]` 与
  `solderIdxCfg[pos]` 用同一个 `pos` 下标。
- `bSuperState` 的置位来自**祭坛被打爆**的旁路（`SSSolderSev::SetAltarBrokenAboutSuperSolder`），
  与出兵主链解耦：打爆祭坛不会立刻出超级兵，要等下一次出兵 tick 才生效。

### 5.4 推进与 CD 回写（易错时序）

| 分支 | pos | times | CD |
| --- | --- | --- | --- |
| 工程车（`bFlag`） | 不动 | **归 0** | `everyTimeSpace`（单只间隔） |
| 普通推进未到线尾 | +1 | 不动 | `everyTimeSpace` |
| 普通推进到线尾（`pos >= totalSolderCfg`） | 归 0 | +1 | `solderTimeSpaceCfg`（波间隔） |
| `AddNPC` 返回 NULL | **不动** | **不动** | **不回写**（`continue` 跳过） |

`AddNPC` 失败时「不推进、不回写 CD」是重要语义：Java `spawnSolderNpc` 返回 null 时同样
`continue`，不会把波次吃掉。

### 5.5 兵线小兵为什么不出 `BornSoler` 广播

- C++ `SendMsgWhenAltarBornSolder`（`SSBattle_Func.cpp:296`）全库**只有两个调用点**：
  `SSBattle_Scene.cpp:388`（`DoAltarBornMonster`）与 `SSGuideBattle.cpp:466`（guide 祭坛兵）。
  `OnBornNPCFunc` **没有任何广播**。
- Unity 侧 `OnNotifyBornSoldierCoroutine`
  （`Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:4110-4132`）收到 `BornSoler` 后
  按阵营取 `effect/building/Altar` 或 `effect/building/Altar_red` **播祭坛特效**。
  若兵线每秒广播一次，客户端会被祭坛特效刷屏。
- 兵线小兵的可见性靠 `AddNPC → EnterBattle → 视野广播`（`GOAppear`），与野怪完全同源，
  不需要额外协议。

---

## 6. 为什么这样设计（本轮 4 个实现决策）

### 决策 1：兵线小兵**不**广播 `BornSoler`

- **依据**：见 §5.5。C++ 的 `BornSoler` 是**祭坛兵专属**广播（函数名里就写着 `Altar`），
  兵线小兵走视野出现。
- **代价**：客户端若对「兵线小兵出现」有专属表现需求（音效 / 特效），当前不会触发。
  change 的 4.3 Unity 联调项应重点确认这一点。

### 决策 2：保留 `m_bIsCanRushNpc` 的等价闸门

- **依据**：C++ 首兵 = 进入 Playing + `eDelay_Solder`，不是建战时刻（§5.2）。
- **Java 实现**：`processSolderBorn` 首次被调用时把 `solderRushNpcArmed` 置位；
  若此刻 CD 已过期（说明选人 / 加载耗时超过 `BatmanDelay`），按 `now + BatmanDelay` 重新起算。
- **为什么不直接照抄内门初值**：照抄会在加载较慢时退化成「一进 Playing 就出兵」，
  与 C++ 外门语义相反。

### 决策 3：引导战短路

- **依据**：`CSSGuideBattle::OnBornNPCFunc`（`SSGuideBattle.cpp:364`）覆盖了基类版本，
  guide 的兵源来自 `AskSSGuideStepComp` 消息而非配置表。
- **Java 实现**：`processSolderBorn` 内 `if (session.supportsGuideBattleSpecialization()) return;`
  （`BattleSpawnSystem.java:291`），与既有 `GuideBattleSession` 的 runtime specialization 一致。

### 决策 4：`SolderBornCfg` 取 13 字段（比最初方案多 `SuperBatmanAltar` / `SuperBatmanWay`）

- **依据**：超级兵解锁要做 `Comp2Vector` 比对，必须有 `superAltarIdx`（要求打爆哪些祭坛）；
  `superSolderPathId` 是 `mSuperSolderCfg.pathId` 的直译，虽然**当前 `processSolderBorn`
  尚未消费它**，但保留字段可以避免下次再回头改配置结构。
- **注**：`superSolderPathId` 目前是「有字段、无消费方」，属已知留白（见 §9）。

### 附：为什么配置不新建 Manager

`SS_MapBaseConfig.xml` 在 Java 侧**已经**被 `MapBaseConfigManager` 加载（解析 `WayID` / `BaseID`
用于基地归属），缺的只是「出兵字段解析器」。`09-出兵系统` 曾建议新增 `MapSolderInfoConfigManager`，
本轮改为**在既有 Manager 上扩字段**，避免同一张表被解析两遍、两份缓存不一致。

---

## 7. 优点 / 局限 / 坑点

### 7.1 优点

- 一条 tick 一个判定、配置驱动，Java 侧核心逻辑约 110 行；
- 兵种 / 波次 / 间隔全部是配置整数，策划改表生效，不需要改代码；
- 与既有 `spawnAltarBornNpc` 骨架复用，落盘路径（GUID / 阵营 / `setOccupyPath` / `resetPos` /
  `registerUnit` / 巡线）与祭坛兵一致，行为可预期。

### 7.2 局限与坑点（迁移时必须知道）

1. **battle 级单 CD 被逐 path 覆盖**：多路径地图只有**最后一条** path 的间隔真正生效。
   Java **1:1 复刻**了这个行为（不是修复）。要改成「按 pathId 各自 `nextBornTimeMillis`」
   必须单开 change，并用测试固化现状。
2. **时间源不统一**：C++ 的 `SetNPCNextBornCDMisec` 内部自取 `GetUTCMiliSecond()`，
   而判定用传入的 `t`。Java 统一用 tick 传入的 `nowMillis`，这是**有意的工程化差异**。
3. **C++ 健壮性为零**：`tPathSolderCfg.find(pathId)->second` 两处未判 `end`、
   `solderIdxCfg[pos]` / `superSolderIdx[pos]` 裸下标、`% charSolderBornTimes` 在配置为 0 时除零 UB。
   Java 全部改成「缺配置 / 越界即跳过并打日志」，且 `charSolderBornTimes <= 0` 视为不出工程车。
4. **`eTips_NPCBorn` 未移植**：C++ 首兵时广播一次提示（`m_mapTips` 只插不删，一场只播一次）。
   Java 本轮**没有**对应广播，属已知留白。
5. **三个功能开关仍未消费**：`solderSwitch / altarSwitch / monsterSwitch` 由
   `NotifySSGameSwitchHandler`（16426）存储但**无消费方**；本轮 `processSolderBorn`
   不查开关（等价于默认开）。若 GM 下发关掉 `solderSwitch`，Java 仍会出兵。
6. **`superSolderPathId` 有字段无消费**：超级兵当前沿用本兵线的 `pathPoints`，
   不切到 `SuperBatmanWay` 指定的路径。

---

## 8. Java 迁移提示

### 8.1 已对齐

| C++ | Java | 状态 |
| --- | --- | --- |
| `InitBattleParamCfg` 的 CD 初值 | `BattleSpawnSystem#initSolderBorn` | 已对齐（额外加 `m_bIsCanRushNpc` 等价闸门） |
| `CheckBornSolder` | `processSolderBorn` 开头的 CD 判定 | 已对齐 |
| 兵种三级优先级 | `processSolderBorn` 的 `chariot / super / normal` 三分支 | 已对齐 |
| `AddNPC` + `SetOccupyPath` | `spawnSolderNpc` | 已对齐（复用祭坛兵骨架） |
| pos/times 推进 + CD 回写 | `processSolderBorn` 尾部 | 已对齐（含 AddNPC 失败不动波次） |
| `SetAltarBrokenAboutSuperSolder` + `Comp2Vector` | `isSuperSolderUnlocked` + `compTwoVectors` | 已对齐（**但有已知偏差，见 §9**） |
| `CSSGuideBattle` 覆盖 | `supportsGuideBattleSpecialization()` 短路 | 已对齐 |
| `SMapSolderInfoCfg` | `MapBaseConfigManager.SolderBornCfg` | 已对齐（13 字段） |

### 8.2 未对齐（下轮候选）

1. 三路 `SSFuncSwitch` 门控（含 `m_bIsCanRushNpc` 的独立字段化）；
2. `eTips_NPCBorn` 首兵提示广播；
3. `superSolderPathId` 的消费（超级兵是否切到 `SuperBatmanWay`）；
4. 按 pathId 拆分 CD（需先固化现有 bug-兼容行为）；
5. `BroadTipsByType(eTips_SuperNPCBorn)` —— C++ 有该枚举但 `OnBornNPCFunc` 未调用，
   属 C++ 半成品，**不要照抄**。

### 8.3 回归测试

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"
cd /c/lastWar/Server_2015021/java_last-war
mvn -pl scene-server "-Dtest=SolderWaveSpawnTest,MapBaseConfigManagerSolderCfgTest" test
```

- `SolderWaveSpawnTest`（5 用例，`battle/system/`）：CD 未到不出兵、首兵延迟重新起算、
  单只间隔推进、波间隔推进 + `times` 递增、工程车分支。
- `MapBaseConfigManagerSolderCfgTest`（4 用例，`config/`）：map1001 四条兵线的 pathId 排序、
  `solderIdx` / `chariotSolderIdx` / `superSolderIdx` 解析、`bornPos` / `bornDir` 解析。

---

## 9. 【待确认】与已知偏差

### 9.1 已知偏差 1：多祭坛兵线的超级兵解锁条件

- **现象**：既有 `BattleSpawnSystem#setAltarBrokenAboutSuperSolder` 是**一次性塞入整条 `altarIdx`**，
  导致「打爆该兵线的任意一个祭坛」就满足 `compTwoVectors`，而 C++ 语义是
  **必须打爆全部配置祭坛**（`curtBrokenAltarIdx` 逐个 `push_back` 后与 `altarIdx` 比对）。
- **影响面**：map1001 每条兵线的 `SuperBatmanAltar` 只有 1 个元素（2 / 3 / 7 / 8），
  两种语义等价，**map1001 不受影响**；多祭坛兵线地图（如有）会提前解锁超级兵。
- **状态**：【待确认】——需要确认是否要在本 change 内修正；若修正，应改为逐个 `push_back` +
  每次都跑 `Comp2Vector`（与 C++ 同构）。

### 9.2 已知偏差 2：CD 基准时间源

- **现象**：Java 的 CD 回写用 tick 传入的 `nowMillis`，C++ 用 `GetUTCMiliSecond()` 自取。
  同一帧内两者可能有毫秒级差异；Java 更自洽，C++ 更「真实」。
- **状态**：【待确认】——当前按「Java 统一用 `nowMillis`」处理，属有意的工程化差异。

### 9.3 未确认项（本轮未验证）

1. **Unity 联调（change 的 4.3 项未完成）**：兵线小兵在客户端是否能正常出现、是否缺少专属表现。
   本文 §5.5 论证了「不该广播 `BornSoler`」，但客户端是否**依赖**该消息做别的处理
   （如小兵计数、UI 提示）尚未验证。
2. **超级兵路径**：`SuperBatmanWay`（`superSolderPathId`，C++ `SSuperSolderCfg.pathId`）
   究竟有没有被任何代码消费？本轮**未检索到消费点**（`OnBornNPCFunc` 用的是外层 `pathId`），
   疑似 C++ 侧的预留字段。Java 保留字段但不消费，与 C++ 现状一致。
3. **`eTips_NPCBorn`**：客户端对该提示的依赖程度未知，本轮未移植。

---

## 10. 源码定位

**C++（绝对路径，只读）**

| 文件 | 位置 | 内容 |
| --- | --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp` | `:536-551` | `m_bIsCanRushNpc` 外门 + `OnAllNPCFunc` 调用 |
| 同上 | `:571-585` | `OnAllNPCFunc` 三路门控（solder 路 `:575`） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Func.cpp` | `:77-172` | **`OnBornNPCFunc` 全段** |
| 同上 | `:84` / `:113-125` / `:132-144` / `:146-169` | 首兵提示 / 兵种选择 / AddNPC+SetOccupyPath / 推进与 CD |
| 同上 | `:222-232` | `InitBattleParamCfg`（CD 初值 `:229-231`） |
| 同上 | `:296` | `SendMsgWhenAltarBornSolder`（祭坛兵专属） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSSolderSev.cpp` | `:12-19` / `:21-24` / `:28+` | `CheckBornSolder` / `SetNPCNextBornCDMisec` / `SetAltarBrokenAboutSuperSolder` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAltarSev.h` | `:26` | `m_AltarBornSolder`（`map<altarId, CurtAltarBornSolder>`，祭坛兵唯一数据源） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAltarSev.cpp` | `:190-213` | `AddAltarSolderIdx`（唯一调用点 `SSBattle_AskHandler.cpp:234`） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp` | `:363+` | `DoAltarBornMonster`（`:388` 发 `BornSoler`） |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGuideBattle.cpp` | `:364` / `:466` | guide 版 `OnBornNPCFunc` / guide 祭坛兵广播 |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgrExt.cpp` | `:203-270` | `LoadSSMapSolderInfoCfg`（字段解析，注意 `bornPosCfg` 变量名错位） |
| 同上 | `:567+` | `GetSSMapFuncDelayTimeCfg` |
| `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h` | `:3241` / `:3249` / `:3270-3305` | `SBornChariotCfg` / `SSuperSolderCfg` / `SMapSolderInfoCfg` |
| `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/MapConfig/SS_MapBaseConfig.xml` | `:3-62` | map1001 四条兵线实测值 |
| `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/MapConfig/SS_DelayConfig.xml` | `:9-15` | map1001 `<BatmanDelay>15000</BatmanDelay>` |

**Java（`java_last-war`，相对路径）**

| 文件 | 位置 | 内容 |
| --- | --- | --- |
| `scene-server/src/main/java/.../config/MapBaseConfigManager.java` | `:126-165` / `:169-194` / `:220-247` | `SolderBornCfg` record / 三个查询入口 / XML 解析 |
| `scene-server/src/main/java/.../config/AltarBornNpcConfigManager.java` | `:88` / `:94` / `:107` | `getFirstSolderBornDelayMillis` / `getPathPoints` / `getPathCamp` |
| `scene-server/src/main/java/.../battle/system/BattleSpawnSystem.java` | `:66-75` / `:88` | `solderNextBornCdMillis` / `solderBornStates` / tick 段 `SOLDIER_BORN` |
| 同上 | `:245-256` / `:275-356` / `:388-428` / `:431-460` | `initSolderBorn` / `processSolderBorn` / `spawnSolderNpc` / 超级兵解锁 |
| `scene-server/src/main/java/.../battle/manager/BattleSession.java` | `:2082-2084` | `initSolderBorn` facade（无业务逻辑） |
| `scene-server/src/main/java/.../battle/manager/BattleSessionRuntimeFactory.java` | `:72-80` / `:196` | 注入 `MapBaseConfigManager` / 装配期调 `initSolderBorn` |
| `scene-server/src/test/java/.../battle/system/SolderWaveSpawnTest.java` | 全文（5 用例） | 波次推进回归 |
| `scene-server/src/test/java/.../config/MapBaseConfigManagerSolderCfgTest.java` | 全文（4 用例） | 配置解析回归 |

---

## 11. 越界发现（本轮不改，仅登记）

1. **`BattleSpawnSystem.java:331` 注释行号有误**：注释写「C++ 工程车分支 `SSBattle_Func.cpp:139-145`」，
   实际工程车分支在 `:146-153`（`curtBornSolderTimes = 0` 在 `:148`）。注释不影响行为，
   建议下轮顺手订正。
2. **`09-出兵系统-小兵刷新触发与出生点.md` §8.1 的方法名与实际不符**：文档建议
   `processSoldierWave` + `SoldierWaveState`、并新建 `MapSolderInfoConfigManager`；
   实际落地是 `processSolderBorn` + `SolderBornState`，配置扩在既有 `MapBaseConfigManager` 上。
   （理由见 §6 附则；09 文档本轮未改动。）
3. **`NotifySSGameSwitchHandler` 的三个开关仍无消费方**：与
   `02-Battle主循环-静态建筑创建与祭坛兵刷新链.md` 登记的越界发现 ① 是同一项，本轮仍未解决。
