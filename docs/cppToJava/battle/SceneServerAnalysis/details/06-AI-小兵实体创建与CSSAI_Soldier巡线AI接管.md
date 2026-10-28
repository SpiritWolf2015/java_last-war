# 06-AI 小兵实体创建与 CSSAI_Soldier 巡线 AI 接管

> 模块：SceneServer / SSBattleMgr（C++）
> 主题：`CSSBattle::AddNPC` 工厂链 → `CSSNPC::LoadNPCCfg` 的 AI 分型装配 → `CSSAI_Soldier` 三态巡线状态机
> 状态：主体结论已逐条回读源码核对；原始考古结论曾出现多处硬伤，已在第 10 节全部标注更正。
> 引用 C++ 一律用绝对路径：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/...`

---

## 1. 背景与范围

本文回答一个问题：MOBA 兵线的小兵（Soldier）在 C++ SceneServer 里是怎么被创建出来、怎么被装配上 AI、又是怎么沿兵线推进/遇敌/回线的。

覆盖：

- 三条刷兵入口：`OnBornNPCFunc`（普通兵/战车兵/超级兵）、`DoAltarBornMonster`（祭坛兵）、`StartBornWildMonster`（野怪，作为对照组说明为什么不设巡线路径）；
- 统一工厂 `CSSBattle::AddNPC` 与 `CSSNPC::LoadNPCCfg` 的 AI 接管判定；
- `CSSAI_Soldier` 的 Walk / Attack / Back 三态机、目标选择 `LookForEnemy`、回线投影 `IfPointNearPath`；
- 相关常量与死代码判定。

**本文不覆盖**：建筑 AI（`CSSAI_Building`）、野怪 AI（`CSSAI_Wild`，仅对比提及）、英雄 AI（`CSSAI_Hero`，仅在吸附野怪处交叉）、技能/伤害结算细节（见 03、05 系列文档）。

---

## 2. 结论摘要

1. **一切 NPC 都从 `CSSBattle::AddNPC`（SSBattle.cpp:1421）这一个工厂出来**：`GetNPCCfg → objIdx<1 才 GenerateObjGUID → new CSSNPC → SetBelongAltar/SetObjEndLife → LoadNPCCfg → BeginAction_Free(false) → EnterBattle(pos,dir) → 建筑入 m_BuildingBaseSet → LoadPassitiveSkill`，任一步失败即 `delete` 并返回 NULL。
2. **AI 类型是在 `LoadNPCCfg`（SSNPC.cpp:73）里按配置分类装配的**，判定式 `if (IfSolider() || (IfWildNPC() && GetBelongAltar() > 0))` → `new CSSAI_Soldier`（SSNPC.cpp:116），否则 Building / Wild。这是配置分类与行为分类刻意解耦的一点：**祭坛兵虽然是野怪配置，但因为 `belongAltar>0`，也走 Soldier 巡线 AI**。
3. **只有 `IfSolider()` 才会被下发巡线路径**：`CSSNPC::SetOccupyPath`（SSNPC.cpp:433）用 `IfSolider()` 守卫后**向下强转** `((CSSAI_Soldier*)m_pAI)->SetOccupyPath(tNode)`，安全性完全依赖判定与 AI 类型不脱钩。
4. **`CSSAI_Soldier::HeartBeat`（SSAI_Soldier.cpp:67）是三态状态机**：`eOccupyState_Walk/Attack/Back`。Walk 态每帧找敌、Attack 态每秒做一次拴绳/换目标检查并交 `CSSAI::AttackHeartBeat`，Back 态回到兵线后恢复 Walk。
5. **到点判定用 `CanWatch(dist, 路径点)`，Walk 态 250、非 Walk 态 1000**（SSAI_Soldier.cpp:75），避免攻击/回线过程中反复回头；路径索引 `SetNowPathIndex` 会 clamp 到 `m_n32NodeNum-1`（SSAI_Soldier.h:46），所以小兵走到末点后就卡在终点继续攻击。
6. **回线点只在 Attack 态且距上次检查 >1000ms 时才算**：先判 `!CanWatch(GetPursueDist(), m_cStartAttackPos)`（离开打位置超过追击距离就撤），再在 `[idx-1, idx+2)` 的线段窗口里用 `IfPointNearPath` 求点到线段最近点，并把索引推进到 `i+1`。
7. **`LookForEnemy`（SSNPC.cpp:195）是两级排序**：先按 `EHateLevel`（数值越小越优先，`eHateLevel_End` 直接跳过），仇恨严格更优才换目标；只有 `pOldEnemy==NULL` 且同级时才用距离平方选最近。候选上限 `maxGuNum = 64`（SSNPC.cpp:205）。
8. **存在若干明确的 C++ 笔误/半成品，移植时不要照抄**：`IfPointNearPath` 的 `(py-y1)^2` 与 `m_fY` 未赋值；`SetOccupyPath` 的 `i > 30` 边界（应为 `>=`，会越界写）；`LookForEnemy(NULL, AttackDist*AttackDist, FALSE)`（SSAI_Soldier.cpp:139）把平方值当距离传，再被 `(maxDist+半径)^2` 平方一次。

---

## 3. 关键类与职责

| 类 | 文件 | 职责 |
|---|---|---|
| `CSSBattle` | `SSBattle.cpp` / `SSBattle_Func.cpp` / `SSBattle_Scene.cpp` | 战斗世界容器；提供 `AddNPC` 工厂、`OnAllNPCFunc` 刷兵总开关、`OnBornNPCFunc` / `DoAltarBornMonster` / `StartBornWildMonster` 三条刷兵路径 |
| `CSSGuideBattle` | `SSGuideBattle.cpp` | 新手关子类，覆写 `OnBornNPCFunc`（:364） |
| `CSSNPC` | `SSNPC.cpp` / `SSNPC.h` | 小兵/野怪/建筑实体；持 `const SNPCCfg*`（只读共享配置，不拷贝）+ 定长技能数组；`LoadNPCCfg` 内装配 AI |
| `CSSAI` | `SSAI.cpp` | AI 基类；`MoveToTar`（:37）、`AttackHeartBeat`（:75）等通用执行器 |
| `CSSAI_Soldier` | `SSAI_Soldier.cpp` / `.h` | 兵线专用状态机，持有定长路径 `m_acOrderPath[30]` 与 `m_n32CurNodeIdx` |
| `CSSAI_Wild` / `CSSAI_Building` | 同名文件 | 对照组：野怪守卫状态机 / 建筑炮台循环 |

协作关系：`CSSBattle` 每 tick 遍历对象调用 `OnHeartBeat` → `CSSNPC::OnHeartBeat`（SSNPC.cpp:48）→ `m_pAI->HeartBeat` 分派到具体 AI 实现；刷兵则由 `CSSBattle::OnHeartBeat`（SSBattle.cpp:162）里的 `OnAllNPCFunc`（:550 调用，:571 定义）按三个配置开关驱动。

---

## 4. 核心函数与调用链

### 4.1 刷兵侧（谁决定生什么、什么时候生）

```
CSSBattle::OnHeartBeat                       SSBattle.cpp:162
  ├─ m_pMoveMgr->OnHeartBeat                 SSBattle.cpp:511
  ├─ 遍历 iterObj->second->OnHeartBeat       SSBattle.cpp:515   → CSSNPC::OnHeartBeat (SSNPC.cpp:48)
  └─ OnAllNPCFunc(tUTCMilsec)                SSBattle.cpp:550（仅当 m_bIsCanRushNpc）
       └─ CSSBattle::OnAllNPCFunc            SSBattle.cpp:571
            ├─ switch solderSwitch  → OnBornNPCFunc(tick)        SSBattle_Func.cpp:77
            ├─ switch altarSwitch   → DoAltarBornMonster(ms)     SSBattle_Scene.cpp:363
            └─ switch monsterSwitch → CheckWildMonsterBorn(ms)   SSBattle_Scene.cpp:245 → StartBornWildMonster (SSBattle_Scene.cpp:290)
```

- **普通兵 `OnBornNPCFunc`（SSBattle_Func.cpp:77）**：`m_SolderSev->CheckBornSolder(tTickSpan)` 判 CD → 取 `GetSSSolderSearPathPointCfg` / `GetSSSolderBornInfoCfg` → 按 `curtBornSolderTimes % charSolderBornTimes` 决定战车兵（chariot）/ 普通兵 objIdx，`bSuperState` 时用 `superSolderIdx` → `AddNPC(objIdx, 0, bornPosCfg, bornDirCfg, camp, 0)` → `pcGO->SetOccupyPath(vecPoint)`。区分 `everyTimeSpace`（同批内间隔）与 `solderTimeSpaceCfg`（整轮间隔）。
- **祭坛兵 `DoAltarBornMonster`（SSBattle_Scene.cpp:363）**：遍历 `m_cpAltarSev->GetCurtAltarInfo()` → 判 `nextBornTime`（:371 与当前 UTC 毫秒比较）/ `maxSolderNum`（`==-1` 表示不限量）→ 循环 `bornNum` 次 `AddNPC(monsterId, 0, bornPos, bornDir, campId, altarId)` → `SendMsgWhenAltarBornSolder` → `UpdateAltarBornSolder` → `pNpc->SetOccupyPath(路径点)`。
- **野怪 `StartBornWildMonster`（SSBattle_Scene.cpp:290）**：random/固定 `monsterId`、阵营 `eGOCamp_AllEnemy`、`AddNPC(..., 0)` → `SetBelongPoint(pointId)` + `SetWMBornPos`，**不调用 `SetOccupyPath`**（由 `CSSAI_Wild` 的出生点守卫逻辑接管）。
- **新手关** `CSSGuideBattle::OnBornNPCFunc`（SSGuideBattle.cpp:364）是覆写版。

### 4.2 实体侧（AddNPC → AI 装配）

```
CSSBattle::AddNPC                                   SSBattle.cpp:1421
  ├─ GetNPCCfg(eOT)
  ├─ un64ObjIdx < 1 才 GenerateObjGUID()            （>0 用于外部指定：召唤物/固定编号）
  ├─ new CSSNPC(guid, camp, objectID, masterGUID, this, mgr)   SSNPC.cpp:24
  ├─ SetBelongAltar(altar) / SetObjEndLife(summonEndTime)
  ├─ LoadNPCCfg(cpsNPCCfg)                          SSNPC.cpp:73
  │    ├─ 填 m_aspSkillArr[c_n32MaxNPCSkillNum]
  │    ├─ m_n32CollideRadius（下限 c_n32MiniCollideRadius，见 §5.7 注意）
  │    ├─ m_sFpMgr.AddBaseGroup / FullHP / FullMP
  │    └─ AI 接管（:116）见下
  ├─ BeginAction_Free(false)
  ├─ EnterBattle(pos, dir)
  ├─ eNPCChild_BUILD_Base → 入 m_BuildingBaseSet
  └─ LoadPassitiveSkill
  （任一步失败 → delete 返回 NULL）
```

`LoadNPCCfg` 的 AI 接管判定（SSNPC.cpp:113-128，已逐行核对）：

```cpp
CSSAI* pAI = NULL;
if(IfSolider() || (IfWildNPC() && GetBelongAltar() > 0)){   // :115
    pAI = new CSSAI_Soldier(this);                          // :116
}
else if(IfNPC_Building()){  pAI = new CSSAI_Building(this); }
else if(IfWildNPC()){       pAI = new CSSAI_Wild(this);     }
if(pAI != NULL){ pAI->SetNormalAttackSkill(m_pNormalAttackSkill); SetAI(pAI); }
```

### 4.3 巡线侧（CSSAI_Soldier 三态）

```
CSSNPC::OnHeartBeat                              SSNPC.cpp:48
  ├─ 生命到期 → BeginAction_Dead
  ├─ 眩晕检查 / CheckRecover
  ├─ m_pAI->HeartBeat  ──────────────► CSSAI_Soldier::HeartBeat   SSAI_Soldier.cpp:67
  │                                     ├─ IfPassitiveState → 停移动 return
  │                                     ├─ CanWatch(250/1000, path[idx]) → SetNowPathIndex(idx+1)   :75/:79
  │                                     ├─ Walk  : LookForEnemy(NULL,0,FALSE) → SetAttackTarget + 记 m_cStartAttackPos
  │                                     │          否则 m_ifMoving==FALSE || m_ifNeedRestartMove → MoveToTar
  │                                     ├─ Attack: 每秒一次（>1000ms）
  │                                     │           ├─ !CanWatch(GetPursueDist(), m_cStartAttackPos) → Back + 求回线点
  │                                     │           ├─ LookForEnemy(当前目标,0) 找更高仇恨 → SetAttackTarget
  │                                     │           ├─ Pursue 态 LookForEnemy(NULL, AttackDist², FALSE)（:139，写法有误）
  │                                     │           └─ AttackHeartBeat  SSAI.cpp:75
  │                                     └─ Back  : CanWatch(500) 或 已停步 && CanWatch(800) → Walk
  ├─ CheckSyncMoveState / OnPassitiveSkillHeartBeat / m_sFpMgr.OnHeartBeat
```

### 4.4 跨模块：英雄吸附野怪时的 AI 暂停

`CSSNPC::AskStopAI`（SSNPC.cpp:441）/ `AskResumeAI`（SSNPC.cpp:447）只对 `IfWildNPC() && GetBelongAltar() <= 0` 生效（下行强转 `CSSAI_Wild`）。调用方在 `SSAI_Hero.cpp`：

- `CSSAI_Hero::AskAbsorbMonster`（SSAI_Hero.cpp:278）内 :333 调 `AskStopAI()`；
- `CSSAI_Hero::TryCancleAbsorb`（SSAI_Hero.cpp:369）内 :373 调 `AskResumeAI()`。

> 注意：原始考古把这两处错挂在 `GetAbsorbCost`（SSAI_Hero.cpp:380，函数体只有祭坛兵 CP 翻倍一行）名下，已在 §10 更正。

---

## 5. 算法语义 / 技术细节

### 5.1 实体与对象数组

- `CSSNPC` 继承 `CSSGameUnit`；配置是 `const SNPCCfg*` **共享只读**，不拷贝；技能是定长 `CSSSkill* m_aspSkillArr[c_n32MaxNPCSkillNum]`（构造即全部 `new`，`LoadNPCCfg` 时按 `aun32SkillList[i]` 逐个挂 `cpsCfg`，`bIfNomalAttack` 的那个升为 `m_pNormalAttackSkill`）。
- 无普攻且非商店（`n32Shop1ID=21002` / `n32Shop2ID=21003`，SSNPC.cpp:71-72）→ 返回 `eEC_NULLCfg`，`AddNPC` 随即 `delete` 返回 NULL。即商店是没有普攻也合法的特例。
- `AddNPC` 的 `objIdx<1` 才 `GenerateObjGUID()`；`>0` 用于外部指定编号（召唤物/固定编号）。
- 战斗内对象用 `m_cGameObjectArray + m_n32FastArrayID` 的**空洞复用**数组（`DelGameArray` 把空位压入 `m_cGameReleased`，仅在槽位号 <100 时记录），规避 vector 搬移（该细节沿用对抗验证结论，本次未亲自复核，见 §10.3）。

### 5.2 AI 接管判定

`IfSolider()`（SSNPC.cpp:188）语义为 `(eNPCCate==eNPCCate_Solider) || GetBelongAltar() > 0`。**结论：祭坛兵 = 野怪配置 + 归属祭坛 > 0 → 走 Soldier AI**，不为祭坛兵再写一套巡线。

### 5.3 路径初始化（CSSAI_Soldier::SetOccupyPath，SSAI_Soldier.cpp:20）

1. `m_n32NodeNum = pathNode.size()`，逐个 `m_acOrderPath[i] = pathNode[i]`；
2. **边界判定写作 `if (i > (UINT32)c_n32MaxOrderPathNode)`** —— 先写后判，存在越界写风险（详见 §7 坑点 e）；被注释掉的旧分支是 `memcpy` + 长度裁剪；
3. `m_eOccupyState = eOccupyState_Walk`；
4. **起始点只看前 4 个节点**（`if(i > 3) break;`），取距离平方最小者 `SetNowPathIndex(i)`；
5. `AskStartMoveToTar(..., &m_acOrderPath[m_n32CurNodeIdx], TRUE, FALSE)` 起步，成功置 `m_ifMoving = TRUE`。
6. 构造函数 `CSSAI_Soldier`（SSAI_Soldier.cpp:8）里 `m_bIfFliter = FALSE` —— **小兵寻路不过滤**。

### 5.4 三态语义

| 状态 | 进入条件 | 每帧行为 | 退出条件 |
|---|---|---|---|
| `Walk` | 初始 / Back 回到兵线 | `LookForEnemy(NULL,0,FALSE)`；有敌 → Attack；否则必要时 `MoveToTar(当前路点)` | 找到敌人 |
| `Attack` | `SetAttackTarget`（SSAI_Soldier.cpp:59） | 每秒一次拴绳/换目标检查 + `AttackHeartBeat` | 超出 `GetPursueDist` → Back；目标死 → `m_ifAttackTarDead` + `TryFree` |
| `Back` | Attack 态拴绳判定失败 | 向 `m_cBackToLinePos` 移动 | `CanWatch(500, 回线点)`，或已停步时 `CanWatch(800, 回线点)` → Walk |

- **拴绳**：`m_cStartAttackPos` 记录开打位置，`GetPursueDist()` 是绳子长度，防止小兵被风筝拉离兵线。
- **索引 clamp**：`SetNowPathIndex`（SSAI_Soldier.h:46）`if (m_n32CurNodeIdx >= m_n32NodeNum) m_n32CurNodeIdx = m_n32NodeNum - 1;` —— 走到末点后索引不再前进。
- `AttackHeartBeat`（SSAI.cpp:75）：两态 `eAttackState_Pursue / eAttackState_UseSkill`；Pursue 每 500ms 比对目标坐标是否变化决定是否重新 `MoveToTar`（`m_tLastTryMoveTime` 另做 300ms 节流，失败才更新，用于防抖）；进 `UseSkill` 前先 `AskStopMoveObjectTar/Dir`，技能 `Start` 失败（CD/缴械）直接返回下次再试。

### 5.5 `LookForEnemy`（SSNPC.cpp:195）

- `FindAroundEmemy(...)` 拉最多 `maxGuNum=64` 个候选 + 距离平方数组（**在 battle 侧做，不走 sight 过滤**）；
- 两级排序：先按 `EHateLevel`（数值越小优先级越高，`eHateLevel_End` 直接跳过，:247）；仇恨**严格更优**才换目标；只有 `pOldEnemy == NULL` 且同级时才用距离平方选最近；
- 距离上限比较式 `distHoh > (maxDist + 目标半径)^2`，`distHoh` 是平方距离 ⇒ **调用方必须传距离而不是距离平方**；
- 子类型特化：`eNPCChild_NPC_Per_AtkBuilding` 只打建筑、`eNPCChild_NPC_Per_Bomb` 只打 `eNPCChild_BUILD_Base`，命中后 `continue` 不再走通用逻辑。

### 5.6 `IfPointNearPath`（SSAI_Soldier.cpp:191）回线投影

在 `[idx-1, idx+2)` 的线段窗口内（循环体 `for(i=idx-1; i<idx+2; ++i)`，`i<0` 跳过，`i >= m_n32NodeNum-1` 跳出），对每段 `[P_i, P_i+1]` 做标准点到线段投影：

```
cross = (P2-P1)·(P-P1);  d2 = |P2-P1|²
cross <= 0    → 取 P1
cross >= d2   → 取 P2
否则          → r = cross/d2，垂足 P1 + r*(P2-P1)
```

取距离平方最小者作为 `m_cBackToLinePos`，并 `SetNowPathIndex(i+1)` —— **推进索引而不是回退**，避免回头走旧路点。

### 5.7 常量

| 常量 | 值 | 位置 |
|---|---|---|
| `c_n32MaxOrderPathNode` | 30 | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:51`（与 A*/`SSMoveObject` 路径格共用同一上限） |
| `c_n32MiniCollideRadius` | **0** | 同文件 :93 ⇒ SSNPC.cpp:104 的下限实际不生效 |
| `c_n32PathPointWatchDist` | 250 | `SSBattleMgr/stdafx.h:250` |
| `n32MaxAtkSpeed` | 5000 | `SSNPC.cpp:22`、`SSHero.cpp:25`（两份，均无使用） |
| `maxGuNum` | 64 | `SSNPC.cpp:205`（函数内局部常量） |
| `n32Shop1ID/n32Shop2ID` | 21002/21003 | `SSNPC.cpp:71-72` |

### 5.8 刷兵节奏

- `OnBornNPCFunc`：`curtBornSolderPos` 轮转兵种表、`curtBornSolderTimes % charSolderBornTimes == 0` 触发战车兵、`bSuperState` → 超级兵；`everyTimeSpace`（同批间隔）vs `solderTimeSpaceCfg`（整轮间隔）。
- `DoAltarBornMonster`：`maxSolderNum == -1` 不限量、`bornNum` 每批个数、`bornSolderSpaceTime` 刷兵 CD。
- 野怪：`DoWildMonsterDead` 写 `nextBornTime = GetUTCMiliSecond() + nextBornTimeCfg`（SSBattle_Scene.cpp:325，绝对 UTC 毫秒），`CheckWildMonsterBorn`/`DoAltarBornMonster` 用 `nextBornTime > tUTCMilsec`（:279/:371）比较 —— **两边同为绝对 UTC 毫秒，量纲一致**。

---

## 6. 为什么这样设计

1. **单一工厂 + 配置驱动的 AI 装配**：`AddNPC` 只管造出来，`LoadNPCCfg` 里按配置分类选 AI 实现。新增兵种只改配置不改代码；祭坛兵复用 Soldier AI，避免为它再写一套巡线。可推断为 C++ 侧刻意把实体创建与行为装配合并在配置加载里，减少一处注册表。
2. **定长数组替代动态容器**（技能数组、路径节点、A* 路径格）：VS2010 时代对内存分配抖动的规避，也让战斗内对象数组可做空洞复用。
3. **低频决策 + 高频执行**：N 个小兵 × 64 候选会放大到 O(N*64)，所以用 1s 仇恨重查、500ms 追击重算、300ms `MoveToTar` 节流换吞吐。
4. **拴绳（`m_cStartAttackPos` + `GetPursueDist`）**：MOBA 兵线玩法的核心约束，防止小兵被风筝拉离兵线。
5. **移动统一走 battle 的 `AskStartMoveToTar` / `AskStopMoveObjectTar`**：AI 不直接改坐标，碰撞/阻挡/同步都在移动系统里收口（见 04 系列文档）。

---

## 7. 优点 / 局限 / 坑点

**优点**：职责清晰（工厂 / 配置装配 / 状态机三层）、配置驱动、状态可观测（`m_eOccupyState` / `m_eAttackState`）、节流点明确。

**局限与坑点（迁移重点）**：

- a) **继承 + 下行强转**（`(CSSAI_Soldier*)m_pAI` in SSNPC.cpp:437、`(CSSAI_Wild*)m_pAI` in :443/:449）替代多态：一旦 `IfSolider()` / `IfWildNPC()` 判定与实际 AI 类型脱钩就是野指针/UB。
- b) `HeartBeat` 的 Attack 分支里 `TIME_TICK tTickSpan = tUTCMilsec - m_tLastWatchEnemyMilsec;` **遮蔽了同名入参**，且把毫秒差塞进 `TIME_TICK`。
- c) `m_tLastWatchEnemyMilsec` 未在构造初始化列表中置 0（构造函数 SSAI_Soldier.cpp:8 只初始化了部分字段）。
- d) **`IfPointNearPath`（SSAI_Soldier.cpp:191）笔误**：垂足距离式写成 `(py-y1)^2` 而非 `(y-py)^2`；返回点 `nearesatPoint` 的 `m_fY` 未赋值（恒 0）。
- e) **`SetOccupyPath` 边界写反**：先 `m_acOrderPath[i] = pathNode[i]` 再判 `i > 30`，应为 `i >= 30`；路径长度 >31 时会越界写到索引 30、31。
- f) **起始最近点只看前 4 个节点**（`if(i > 3) break;`），长路径且出生点靠后时会选错起点。
- g) **`LookForEnemy(NULL, AttackDist * AttackDist, FALSE)`**（SSAI_Soldier.cpp:139）把平方值当距离传，再被 `(maxDist+半径)^2` 平方一次 ⇒ 实际约等于没有距离约束。**疑似 bug，不要照抄。**
- h) `LookForEnemy` 的 `maxDist` 语义（距离 vs 平方距离）在调用方之间不一致（Walk/Attack 传 0，:139 传平方）。
- i) 索引 clamp 到 `m_n32NodeNum-1` 使小兵在末点卡住继续攻击——这是**刻意行为**，不是 bug，Java 需保留。

---

## 8. Java 迁移提示

**落点（已存在的承载类，优先复用而不是新建）**：

| C++ | Java | 位置 |
|---|---|---|
| `AddNPC` 三条刷兵路径 | `battle/system/BattleSpawnSystem` | `spawnAltarBornNpc`(BattleSpawnSystem.java:428) / `spawnGuideNpc`(:464) / `spawnWildMonsterNpc`(:502) |
| NPC 运行时状态 | `gameobject/unit/NPC.java` | `belongAltar/belongPoint/wmBornPos/occupyPath`、`setOccupyPath`(:133)、`applyOccupyPathMoveIfNeeded`(:207)，均带防御性拷贝 |
| AI 分型 | `NPC.resolveAiKind()`(NPC.java:443) → `AIController.resolveNpcStrategyType`(:115) 转调 | 已覆盖 `belongAltar>0 → SOLDIER`（见第 6 条） |
| 巡线执行 | `ai/AIController.java` 的 `NpcStrategyType.SOLDIER` 分支 | `executeSoldierPatrol`(:491)、`prepareSoldierReturnTarget`(:510)、`findNearestPathReturnTarget`(:531) |

若需把巡线细节从 `AIController` 抽出，新建 `battle/system/SoldierPatrolService` 或 `battle/world/*Service`，`BattleSession` 只做单行委托（红线：BattleSession 不做业务实现）。

**差异与注意**：

1. Java 侧路径是 `List<Position>` + `soldierPathIndex`，无 30 节点上限 ⇒ C++ 的越界/截断问题天然消失；但**只看前 4 个节点找最近起点**和**末点 clamp** 这两条语义要显式实现，否则兵线行为与 C++ 不一致。
2. C++ 的 `CanWatch(250/1000)` 到点判定，Java 应换成**平方距离比较**，不要引入 `sqrt`。
3. `findNearestPathReturnTarget`（:531）遍历整条路径取最近段，C++ 只看 `[idx-1, idx+1]` 的局部窗口 ⇒ Java 可能把 `soldierPathIndex` 回跳到很靠前的段。**建议保留 C++ 的局部窗口语义**，否则兵线会错乱。
4. C++ 的 `AttackDist*AttackDist` 错误写法**不要复刻**；Java 直接传攻击距离，在比较处平方。
5. `IfPointNearPath` 的 `(py-y1)^2` 笔误与 `m_fY=0` **不要复刻**（Java 现有投影实现比 C++ 更正确）。
6. 归属祭坛的野怪走 Soldier AI 这条**已经实现，不是缺口**：`NPC.resolveAiKind()`（NPC.java:443-473）中 `MONSTER && belongAltar<=0 → WILD`(:450)、`npcCate==1 && belongAltar>0 → SOLDIER`(:466)、末尾兜底 `belongAltar>0 → SOLDIER`(:470-472)；`AIController.resolveNpcStrategyType`(:115) 只是转调它。**迁移时只需保证这条不被改坏**（原始结论曾把它当成缺口，已推翻）。
7. 1s 仇恨重查、500ms 追击重算、300ms `MoveToTar` 节流应对齐到 battle tick（`TICK_INTERVAL_MS=50`）计数，**不要用系统时间、不要另起虚拟线程**（红线：虚拟线程只走 `VirtualExecutors`）。
8. `FindAroundEmemy` 的 64 上限在 Java 侧对应 sight/AOI 查询，需确认上限一致。
9. C++ `CSSNPC::SetOccupyPath` 的只有 Soldier 才能设路径的守卫，Java 侧应有等价守卫（`NPC.isSoldier()` NPC.java:489 已走 `resolveAiKind()==SOLDIER`），不要在野怪/建筑上误调。

---

## 9. 源码定位

文件相对 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/`：

| 文件 | 关键行 |
|---|---|
| `SSBattle.cpp` | 162 `OnHeartBeat`、511/515 遍历对象心跳、550 调 `OnAllNPCFunc`、571 `OnAllNPCFunc`、1421 `AddNPC` |
| `SSBattle_Func.cpp` | 77 `OnBornNPCFunc` |
| `SSBattle_Scene.cpp` | 245 `CheckWildMonsterBorn`、279 `nextBornTime > tUTCMilsec`、290 `StartBornWildMonster`、325 `nextBornTime = now + cfg`、337 `SetWildNPCGroupCurEnemy`、363 `DoAltarBornMonster`、371 祭坛刷兵时间判定 |
| `SSGuideBattle.cpp` | 364 `OnBornNPCFunc`（新手关覆写） |
| `SSNPC.cpp` | 22 `n32MaxAtkSpeed`、24 构造、48 `OnHeartBeat`、71-72 商店 ID、73 `LoadNPCCfg`、104 碰撞半径下限、115-116 AI 接管、148 `SendSummonLifeMsg`、188 `IfSolider`、195 `LookForEnemy`、205 `maxGuNum=64`、410 调 `CheckSummonGUNEndLife`、433 `SetOccupyPath`、441 `AskStopAI`、447 `AskResumeAI` |
| `SSAI_Soldier.cpp` | 8 构造、20 `SetOccupyPath`、59 `SetAttackTarget`、67 `HeartBeat`、75 `CanWatch(250/1000)`、76-78 注释掉的新算法、139 `AttackDist*AttackDist`、191 `IfPointNearPath` |
| `SSAI_Soldier.h` | 21 `class CSSSoldier;`（死声明）、46 `SetNowPathIndex` clamp |
| `SSAI.cpp` | 37 `MoveToTar`、75 `AttackHeartBeat` |
| `SSAI_Hero.cpp` | 278 `AskAbsorbMonster`（内含 :333 `AskStopAI`）、369 `TryCancleAbsorb`（内含 :373 `AskResumeAI`）、380 `GetAbsorbCost` |
| `SSGameUnit.cpp` | 608 `CheckSummonGUNEndLife` 定义、627 调 `SendSummonLifeMsg` |
| `stdafx.h` | 250 `c_n32PathPointWatchDist = 250` |
| `../../CommonCPlus/Include/FBAll_Const.h` | 51 `c_n32MaxOrderPathNode = 30`、93 `c_n32MiniCollideRadius = 0` |

---

## 10. 【待确认】与勘误记录

> 本文所依据的原始考古结论**未通过完整的对抗验证**，回写时已逐条回读 C++ 源码。以下分三类记录：已被推翻的条目、本次复核新发现的小偏差、仍未确认的点。

### 10.1 已推翻 / 已更正的条目（原始结论错，本文已按更正后写法成文）

| # | 原始结论 | 更正（已核对源码） |
|---|---|---|
| 1 | `entry_points` 把 `OnHeartBeat` 标到 `SSNPC.cpp:73` | `:73` 是 `LoadNPCCfg`；`CSSNPC::OnHeartBeat` 在 **:48**（与原始结论自身 `main_chain` 自相矛盾）。已核实：48 / 73 / 116 / 188 / 195 / 433 / 441 / 447 全部对得上 |
| 2 | `main_chain` 末条把 `AskStopAI`/`AskResumeAI` 挂在 `GetAbsorbCost` 名下 | `GetAbsorbCost`（SSAI_Hero.cpp:380）函数体只有祭坛兵 CP ×2 一行；两处调用实际在 `AskAbsorbMonster`（:278）内 :333 与 `TryCancleAbsorb`（:369）内 :373。**被调方 SSNPC.cpp:441/447 及其 `IfWildNPC() && GetBelongAltar()<=0` 限定是对的，只是归属函数写错** |
| 3 | `dead_code_risk` 判 `SetWildNPCGroupCurEnemy` 为疑似死代码、可丢弃 | 有真实调用点：`SSAI_Wild.cpp:109`、`SSSkillEffect_Caculate.cpp:60`。**不是死代码**，但函数体是半成品（`sAtkGUID` 赋值后未使用即 `return TRUE`），应按半成品/无效实现标注 |
| 4 | `SendSummonLifeMsg` / `CheckSummonGUNEndLife` 调用点未确认、需另行确认 | 二者均为活代码：`SendSummonLifeMsg` 有调用点 `SSGameUnit.cpp:627`、`SSSkillEffect_Summon.cpp:83`；`CheckSummonGUNEndLife` 定义在 `SSGameUnit.cpp:608`（非 NPC 私有），`SSNPC.cpp:410` 调用 |
| 5 | `out_of_scope_findings` 第 1 条：Java 未实现祭坛兵 → SOLDIER，是缺口 | **缺口不存在**：`NPC.resolveAiKind()`（NPC.java:443-473）已实现该语义（:450 / :466 / :470-472），`AIController.java:115` 只是转调。§8 第 6 条已改为保持不被改坏 |
| 6 | `out_of_scope_findings` 第 5 条：`nextBornTime` 量纲疑似不一致 | 量纲一致：`DoWildMonsterDead` 写 `nextBornTime = GetUTCMiliSecond() + nextBornTimeCfg`（SSBattle_Scene.cpp:325，绝对 UTC 毫秒），比较处 `nextBornTime > tUTCMilsec`（:279/:371）同为绝对 UTC 毫秒 |

### 10.2 本次复核新发现的小偏差（原始结论未提及或写错）

- `AIController.executeSoldierPatrol` 在 **:491**（原记 492）、`BattleSpawnSystem.spawnGuideNpc` 在 **:464**（原记 465）、`spawnWildMonsterNpc` 在 **:502**（已复核）。
- `n32MaxAtkSpeed = 5000` 除 `SSNPC.cpp:22` 外，在 `SSHero.cpp:25` 还有一份（同样无使用）。
- `c_n32MiniCollideRadius` 在 `FBAll_Const.h:93` 实为 **0**，故 SSNPC.cpp:104 的碰撞半径下限实际不生效。
- `LookForEnemy(NULL, AttackDist*AttackDist, FALSE)` 在 **SSAI_Soldier.cpp:139**（原结论记为 :130）。
- SSAI_Soldier.cpp 中被注释掉的新算法（越过那条 X 的界限）在 **:76-78**；**:75 是活代码** `CanWatch(250/1000)`，原始结论写 75-78 是注释代码会把活代码误判为死代码。
- `AskStopAI` 所在函数原名被写作 `StartAbsorb`，实际函数名是 `CSSAI_Hero::AskAbsorbMonster`（SSAI_Hero.cpp:278）。

### 10.3 仍未确认的点（**不要当作结论使用**）

1. **`AddNPC` 失败路径是否回退对象槽位**：`EnterBattle` 失败时 `delete` 指针，但 `m_cGameObjectArray` 的槽位是否已在 `EnterBattle` 内部被占用、失败时是否回退，本次未核实（属 battle 对象管理，另一模块）。
2. **对象空洞复用细节**：`m_cGameReleased` 仅在槽位号 <100 时记录这一说法沿用对抗验证结论，本次未在 SSBattleMgr 内检索到该符号（可能定义在 `SSBattle.h` 或其它文件），**未亲自复核**。
3. **`SSBattle_Func.cpp` 中 `#if 1` 包裹的 super solder 调试日志（ELOG）与 `DoNPCBuildDead` 里的乱码注释**是否确为调试残留：未逐行复核。
4. **野怪 AI 的 `StopAI/ResumeAI` 具体行为**（`CSSAI_Wild`）：本文只在吸附暂停处交叉，未展开。
5. **`CSSGuideBattle::OnBornNPCFunc`（SSGuideBattle.cpp:364）与基类版本的差异点**：行号已确认，函数体差异未逐行比对。
6. **Java 侧 `applyOccupyPathMoveIfNeeded`（NPC.java:207）把整条路径作为 waypoints 并取末点为 target 调 `moveToPositionWithPath`**，与 C++「一次只推进一个路点 + 250/1000 到点判定」的语义不同 —— 该差异已被指出（原始 `out_of_scope_findings` 第 2 条），但**是否会造成行为偏差、是否要改，未做结论**。

---

## 11. 死代码判定（已核对调用点）

| 项 | 位置 | 判定 |
|---|---|---|
| `class CSSSoldier;` 前向声明 | `SSAI_Soldier.h:21` | **死声明**：全 SceneServer 仅此一处，无 `CSSSoldier.cpp/.h`、无 `new`。Java 侧不要造同名类 |
| `SetOrderNextNodeIdx` / `GetOrderNextNodeIdx` / `m_goOrderNextNum` | `SSNPC.h:111-112` | **死代码**：全 SceneServer 无调用点 |
| `n32MaxAtkSpeed = 5000` | `SSNPC.cpp:22` + `SSHero.cpp:25` | 无使用 |
| 注释掉的新算法 X 轴判定 | `SSAI_Soldier.cpp:76-78` | 已废弃，不移植 |
| `SetOccupyPath` 里注释掉的 `memcpy` / 长度裁剪分支 | `SSAI_Soldier.cpp` 开头 | 已废弃，不移植 |
| `SetWildNPCGroupCurEnemy` | `SSBattle_Scene.cpp:337` | **活代码但半成品**（调用点：`SSAI_Wild.cpp:109`、`SSSkillEffect_Caculate.cpp:60`）。Java 侧 `MapNpcManagement.setWildNpcGroupCurEnemy` 已有对应实现，详见 `map-npc-management.md` |
| `SendSummonLifeMsg` / `CheckSummonGUNEndLife` | `SSNPC.cpp:148` / `SSGameUnit.cpp:608` | **活代码** |

---

## 12. 2026-10-28 补充：兵线推进游标阈值的 C++ 语义与 Java 落点

> 关联：`03-单位与伤害结算-NPC基础属性装载与出场HPMP补发.md`（同一 commit `14d28611` 的血量修复）、
> `04-移动系统-TARGET模式越过目标点即抵达.md`（同一现象的另一半根因）

### 12.1 事实核对（本轮已复核）

- `c_n32PathPointWatchDist = 250` 定义在 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/stdafx.h:250`。
- 唯一使用点是 `SSAI_Soldier.cpp:75`：

```cpp
if (m_pcSoldierGU->GetCurPos().CanWatch((FLOAT)(eOccupyState_Walk == m_eOccupyState?c_n32PathPointWatchDist:1000),
                                        &m_acOrderPath[m_n32CurNodeIdx])){
```

  即 **Walk 态用 250、非 Walk（Attack/Back）态用 1000**，与本文第 5 条结论一致（此处为再确认，非新增）。

### 12.2 Java 侧的实际偏差与修复

- 修复前：`AIController#executeSoldierPatrol` 里写死 `isNear(..., 2.0f)`。
  2 是"米"量级的经验值，而 C++ 的 250 与坐标/速度同一量纲（小兵 `n32MoveSpeed=590`），
  被阻挡或略微偏离的小兵永远进不了 2 的邻域 ⇒ 游标推不动 ⇒ 兵线小兵原地踏步。
- 修复后（`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/AIController.java:44`、`:503` 附近）：

```java
/** 对齐 C++ c_n32PathPointWatchDist = 250（stdafx.h:250）：
 *  小兵走到距当前路径点 250 以内即认为"已看到该点"，游标推进到下一个路径点。 */
private static final float SOLDIER_PATH_POINT_WATCH_DIST = 250.0f;
```

- 状态：✅ 已对齐。

### 12.3 与"最后一步截断"是同一现象的两半

兵线小兵不动 = **①游标推不动**（阈值 2 → 250）+ **②位移永远到不了点**（越过目标点震荡，
见 `04-移动系统-TARGET模式越过目标点即抵达.md`）。只修任意一半都仍然不动，排查时要一起看。

### 12.4 迁移提示

- 阈值必须和坐标/速度同量纲，不要凭"看起来合理的米数"填；C++ 侧 250/1000 都是裸距离值。
- `isNear` 若内部是平方比较，阈值也要平方，避免单位混用。
- 非 Walk 态的 1000 与 Walk 态的 250 是**两个不同阈值**（防止攻击/回线过程中反复回头），不要统一成一个常量。

