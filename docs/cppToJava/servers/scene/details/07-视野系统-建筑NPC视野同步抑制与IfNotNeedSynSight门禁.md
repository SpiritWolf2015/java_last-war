---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-06
---

# 07 - 视野系统：建筑类 NPC 视野同步抑制与 C++ `IfNotNeedSynSight` 门禁

> 本文沉淀 openspec change `fix-battle-building-sight-sync`（已实施、活动待归档）的 C++ 语义、
> 配置实证与 Java 落点。C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，
> Unity 只读根 `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号 2026-12-06 经 Read 逐段复核，
> Java 生产落点经 `git status --short` + 全库 grep 复核。检索排除 `CommonCPlus/` 与 `ThirdFunc/`
> （`FBAll_Const.h` 按常量出处单独引用）。

## 背景与范围

用户实证推翻上一轮结论：**同一个 `lastWar_unityClinet.exe` 连 C++ 服务器能正常显示箭塔，
连 Java 服务器才不显示**。上一轮把「#1 箭塔未实例化」定性为「客户端 output 资源包缺
`Monsters/Jianta_B` / `Altar_B` prefab、服务端 14 条静态建筑与 GOAppear 下发正确、Java 侧无可修项」
是错误的。既然是同一个 Unity exe，客户端 `resources.assets` 内建筑模型/场景预置资源没问题，
根因只可能在 Java 侧下发了 C++ 不会下发的消息。

本文聚焦「`CSSNPC::IfNotNeedSynSight` 门禁 → `OnAppearInSight`/`OnDisappearInSight` →
`conf/CSBattleMgr/MapObjCfg.xml` 的 `ReplaceID` 场景预置 → `NPCCfg.xml` 14 个建筑 type →
Java `SightNotifyService` 缺口与修复」这一条窄链；不覆盖广播分层总览
（见 `details/07-视野与广播系统-广播分层与消息路由.md`）、AOI 与 watcher 补发
（见 `details/07-视野系统-AOI与Watcher补发机制.md`）、静态建筑创建与 objGUID 三域口径
（见 `details/02-Battle主循环-静态建筑创建与祭坛兵刷新链.md`、
`details/02-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`）。

## 结论摘要

1. C++ `SSNPC.cpp:478-493` 的 `CSSNPC::OnAppearInSight` 有门禁
   `if (FALSE == IfNotNeedSynSight()) SendAppearMsg(cTempUserMap, m_cpsNPCCfg->eOT)`；
   `SSNPC.cpp:505-509` 定义 `IfNotNeedSynSight() = IfNPC_Building() &&
   eNPCCateChild != eNPCChild_Summon(20) && eNPCCateChild != eNPCChild_Summon_End(30)`，
   而 `SSNPC.h:50-54` 的 `IfNPC_Building()` 即 `eNPCCate == eNPCCate_Building(3)`
   （常量 `FBAll_Const.h:1103-1131`）。⇒ **建筑类 NPC 从不下发 GOAppear**。
2. `SSNPC.cpp:495-503` 的 `OnDisappearInSight` 在 `IfNotNeedSynSight()` 时直接 `return`，
   建筑也不进 `SendDisppearMsg`。
3. 但 `OnAppearInSight` 中 `SendHPMPMsg`、`GetCurBattle()->SyncState`、
   `CheckGUnitNPCICO(eAltarBornNPCType_Add, ...)` 在门禁之外**无条件**调用 ⇒
   C++ 只是不创建客户端实体，状态快照照发。
4. `conf/CSBattleMgr/MapObjCfg.xml` 每条带 `ReplaceID`
   （`JLTPS001`/`WLTPS001` 箭塔、`JLBYPS001`/`WLBYPS001` 祭坛、`JLZJDPS001`/`WLZJDPS001` 基地），
   与 `SSBattle_Scene.cpp:22-41` `LoadMapConfigNpc` 的 `un32ObjIdx` 一一对应 ⇒
   客户端建筑由**地图场景预置**，服务端只按 objguid 同步状态，不下发 GOAppear。
5. `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml` 实测 14 个静态建筑 type 全为
   `eNpcType=3`（Building）、`eNpcChildType` ∈ {0,10,11,12,13}，均非 20/30
   ⇒ C++ 门禁对它们**全部命中**。
6. Java 侧 `SightNotifyService.sendUnitsAppear*` 无该门禁，把 14 个建筑的 `obj_type_id`
   下发 GOAppear；客户端 `OnNetMsg_NotifyGameObjectAppearCoroutine`
   （`CGLCtrl_GameLogic_MsgHandler.cs:3124-3196`）按 `obj_type_id` 走 `NpcManager.CreateEntityModel`
   → `EntityManager.cs:195-210` 拼 `Monsters/` + `NpcName` → `GameObjectPool.cs:104-124` 报
   `can not find the resourceMonsters/Jianta_B`/`Altar_B` 与 `Handle Error msgid: 12`。
   `can not find the resource` 是客户端被错误 GOAppear 引导去动态创建本该场景预置的建筑，
   而非资源包缺 prefab。
7. 本轮修复对齐 C++ 门禁，并**保留** HPMP / HeroInfo / SummonLife / State / AltarIcon 快照。

## 关键类与职责

| C++ | 职责 |
| --- | --- |
| `CSSNPC::OnAppearInSight`（`SSNPC.cpp:478-493`） | 视野出现回调；`FALSE == IfNotNeedSynSight()` 才 `SendAppearMsg` 与 `CheckSummonGUNEndLife`，其余三个状态快照无条件执行 |
| `CSSNPC::OnDisappearInSight`（`SSNPC.cpp:495-503`） | 视野消失回调；`IfNotNeedSynSight()` 为真直接 return，否则 `SendDisppearMsg` |
| `CSSNPC::IfNotNeedSynSight`（`SSNPC.cpp:505-509`） | 抑制判定：建筑类且子类非召唤物起止值 |
| `CSSNPC::IfNPC_Building`（`SSNPC.h:50-54`） | `m_cpsNPCCfg->eNPCCate == eNPCCate_Building` |
| `CSSGameUnit::SendAppearMsg`（`SSGameUnit.cpp:991-1016`） | 组 GOAppear 且**不设** `obj_type` 字段；`SSNPC.cpp:482` 传 `m_cpsNPCCfg->eOT`，`SSHero.cpp:2138` 传 `m_cpsHeroCfg->eOT` |
| `CSSBattle::LoadMapConfigNpc`（`SSBattle_Scene.cpp:22-41`） | `AddNPC(rsObjCfg.eObjTypeID, rsObjCfg.un32ObjIdx, ...)` 按地图配置创建 14 条静态 NPC |

| Java | 职责 |
| --- | --- |
| `UnitCfgConsts` | 顶层常量类；本轮增 `NPC_CATE_CHILD_SUMMON=20` / `NPC_CATE_CHILD_SUMMON_END=30`（对齐 `FBAll_Const.h:1113-1114`，按 J1 放 `*Consts`） |
| `NpcUtils.isNotNeedSynSight(NPC)` | `cfg.npcCate == NPC_CATE_BUILDING` 且 `npcCateChild` 非 20/30；配置缺失返回 false（不抑制） |
| `SightNotifyService.isSightSyncSuppressed(GameUnit)` | `unit instanceof NPC npc && NpcUtils.isNotNeedSynSight(npc)`；GOAppear 与 DisappearInfo 组包跳过抑制单位 |
| `BattleService.bootstrapBattleWorldIfNeeded` | 批量 GOAppear 只含英雄，不受影响 |

## 核心函数与调用链

**C++ 抑制链**（`ISSightObject::OnAppearInSight`）：

```
CSSNPC::OnAppearInSight(cTempUserMap)                     SSNPC.cpp:478
  → if (FALSE == IfNotNeedSynSight())                     :480
      → SendAppearMsg(cTempUserMap, m_cpsNPCCfg->eOT)     :482 → SSGameUnit.cpp:991-1016 组 GOAppear
      → CheckSummonGUNEndLife(eSummonFunc_One, NULL)      :484
  → SendHPMPMsg(cTempUserMap)                            :487 （无条件）
  → GetCurBattle()->SyncState(this, cTempUserMap)        :489 （无条件）
  → CheckGUnitNPCICO(eAltarBornNPCType_Add, ...)         :492 （无条件，祭坛小兵头像）
CSSNPC::IfNotNeedSynSight()                              :505-509
  → IfNPC_Building()                                     → SSNPC.h:50-54 (eNPCCate==3)
  → && eNPCCateChild != eNPCChild_Summon(20)
  → && eNPCCateChild != eNPCChild_Summon_End(30)
CSSNPC::OnDisappearInSight(cTempUserMap)                 :495
  → if (IfNotNeedSynSight()) return;                     :497-500
  → SendDisppearMsg(cTempUserMap)                       :502
```

**错误链路（修复前 Java）**：

```
SightNotifyService.sendUnitsAppear* 对 validUnits 全量 builder.addInfo(buildAppearInfo(unit))
  → 14 个建筑 obj_type_id=21004/21005/21008/21009/... 进 GOAppear
  → CGLCtrl_GameLogic_MsgHandler.cs:3124-3196 OnNetMsg_NotifyGameObjectAppearCoroutine
  → NpcManager.CreateEntityModel → EntityManager.cs:195-210 拼 "Monsters/" + NpcName
     （NpcManager.GetModeName = ConfigReader.GetNpcInfo(id).NpcName；21005→Jianta_B、21009→Altar_B）
  → GameObjectPool.cs:104-124 loadImmediate 返回 null ⇒ "can not find the resource"
  → NetworkManager.DealWithMsg ⇒ "Handle Error msgid: 12"
```

**修复后 Java**：

```
SightNotifyService.sendUnitsAppear
  → for (unit : units) validUnits.add(unit)  （保持全量）
  → if (isSightSyncSuppressed(unit)) continue;   :89 → :574-575 isSightSyncSuppressed
      （unit instanceof NPC npc && NpcUtils.isNotNeedSynSight(npc) → NpcUtils.java:131-136）
  → appearUnits.add(unit); builder.addInfo(buildAppearInfo(unit))
  → if (msg.getInfoCount() > 0) 才发 GOAppear 并打 [SIGHT_APPEAR]，但**不再 return**，继续发快照
  → HPMP / HeroInfo / SummonLife / State / AltarIcon 按 validUnits 全量下发
sendUnitsDisappear / sendUnitsDisappearToWatchers 的 objGuids 只收未抑制单位（:164/:215/:254）
```

## 算法语义 / 技术细节

1. **门禁是「分类」不是「阵营/位置」**：判定只读 NPC 配置的 `eNPCCate` 与 `eNPCCateChild`，
   与视野距离、watcher 阵营、AOI diff 无关；是 `CSSNPC` 的方法而非 `CSSightMgr` 的规则。
2. **两个召唤子类例外**：`eNPCChild_Summon(20)` 与 `eNPCChild_Summon_End(30)`
   （`FBAll_Const.h:1113-1114`）即便 `eNPCCate==3` 也要下发 GOAppear，否则召唤建筑无法动态创建。
   14 个静态建筑 `eNpcChildType` ∈ {0,10,11,12,13}，无一落入例外。
3. **配置真值**（`central-server/src/main/resources/CSBattleMgr/NPCCfg.xml`，26 处 `eNpcType=3`
   中静态建筑相关的 14 个 type）：`21002 shop_2(3,12)`、`21004 Jianta_A(3,13)`、
   `21005 Jianta_B(3,13)`、`21006 Base_A(3,11)`、`21007 Base_B(3,11)`、
   `21008 Altar_A(3,10)`、`21009 Altar_B(3,10)`、`21014 Quashuita_A(3,0)`、
   `21015 Quanshuita_B(3,0)` 等 ⇒ 全部命中抑制门禁。
4. **`ReplaceID` 是客户端契约**：`conf/CSBattleMgr/MapObjCfg.xml` 的 `un32MapID=1001` 14 条与
   `scene-server/src/main/resources/map/SS_MapObjConfig.xml` 的 MapID=1001 14 条
   （ObjIdx / ObjTypeId / Camp）逐条一致；C++ 侧多出 `ReplaceID`：
   `JLTPS001`/`WLTPS001`（箭塔）、`JLBYPS001`/`WLBYPS001`（祭坛）、
   `JLZJDPS001`/`WLZJDPS001`（基地），`21002/21014/21015` 为 `0`。
   客户端建筑实体 GUID = objIdx（见 `details/02-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`），
   靠 `ReplaceID` 关联场景预置，服务端只按 objguid 同步状态。
5. **`SendAppearMsg` 不设 `obj_type`**：`SSGameUnit.cpp:991-1016` 组 GOAppear 且**不设** `obj_type`，
   `eOT` 作为 `obj_type_id` 传入；`GOAppear.info` 里的 `obj_type_id` 就是引导客户端
   `CreateEntityModel` 的那个字段。
6. **`validUnits` 与 `appearUnits` 分离**：修复保留 `validUnits` 全量用于快照，
   只对 GOAppear builder 与 `appearUnits`（`[SIGHT_APPEAR]` 日志）过滤；
   `msg.getInfoCount() <= 0` 时跳过 GOAppear 但不再 `return`，是对齐 C++「不发 GOAppear
   却仍调 `SendHPMPMsg`/`SyncState`/`CheckGUnitNPCICO`」的关键。

## 为什么这样设计

- C++ 把「静态建筑」与「地图场景预置」绑定，是因为这些建筑的模型/位置/血条框架都在地图资源里，
  服务端只需按 objguid 推状态；再发 GOAppear 会让客户端用 NPC 怪物模型通道
  （`Monsters/` + `NpcName`）二次创建，而配置表里根本没有对应 prefab。
- `IfNotNeedSynSight` 挂在 `CSSNPC` 而不是视野管理器，是因为「是否需要下发出现消息」是
  NPC 分类的固有属性，`CSSightMgr` 只负责 diff 与 watcher 聚合，不该知道 NPC 配置。
- 例外值 20/30 用配置子类而不是新增字段，让「召唤出来的临时建筑」复用同一 `eNPCCate==3`，
  只在 `eNPCCateChild` 上区分动态创建与否。
- Java 侧把抑制判定放在 `NpcUtils` + `UnitCfgConsts`、`SightNotifyService` 只做
  `isSightSyncSuppressed` 组合，遵守常量按 J1 放 `*Consts` 顶层类、判定复用既有
  `getNpcTypeConfig(NPC)`，不给视线服务塞配置解析逻辑，也不改协议 / 线程模型 / `BattleSession`。

## 优点 / 局限 / 坑点

- 优点：修复面收敛在视野通知出口一处，14 个静态建筑、场景预置契约、状态快照链全部不变；
  抑制判定与常量分层清晰，可用定向测试锁定 14 个 type 与两个例外值。
- 坑点 1：`can not find the resourceMonsters/Jianta_B` 极易被误读为「Unity 资源包缺 prefab」。
  决定性证伪是**同一 exe 连 C++ 正常、连 Java 才不显示**；`resources.assets` 里
  `Jianta_A/B`、`Altar_A/B` 只在 NPC 配置表出现是**正常现象**（它们本就是场景预置，
  不该走 `Monsters/` 通道）。
- 坑点 2：`msg.getInfoCount() <= 0` 若沿用旧逻辑直接 `return`，会连带吞掉 HPMP / State /
  AltarIcon 快照，与 C++ 无条件调用相反；「跳过 GOAppear 但继续发快照」是必须保的语义。
- 局限：配置缺失时 `isNotNeedSynSight` 返回 false（不抑制），是有意的保守兜底；
  若出现配置装载不全，建筑会被错误下发 GOAppear，属于配置链路问题而非门禁缺失。
- 【待确认】（规则 5）：Unity 真机全流程联调（同 exe 连 C++/Java 对照）由用户实证给出，
  本轮以定向测试 + 生产落点 + 配置与客户端链实证替代，SHALL NOT 写成
  「真机全流程联调已通过」；`[SIGHT_APPEAR]` 修复后不再出现 14 个建筑 type 的运行实证
  属 change `tasks.md` 2.1 的收尾验证，以主 agent 复核为准。

## Java 迁移提示

- 视野通知出口 SHALL 按 C++ `CSSNPC::IfNotNeedSynSight` 判定抑制单位：
  `npcCate == 3` 且 `npcCateChild` 非 20/30；配置缺失 SHALL 返回 false（不抑制）。
- GOAppear 与 DisappearInfo 组包 SHALL 跳过抑制单位，`[SIGHT_APPEAR]` 日志只打印真正下发的单位；
  英雄/野怪/士兵/召唤建筑 SHALL NOT 被抑制。
- `validUnits` SHALL 保持全量，HPMP / HeroInfo / SummonLife / State / AltarIcon 快照 SHALL
  继续按既有链路下发；`msg.getInfoCount() <= 0` SHALL NOT 提前 return。
- SHALL NOT 伪造 `obj_type_id` 映射、SHALL NOT 改只读 Unity/C++ 源、SHALL NOT 改协议或 `BattleSession`。
- 常量 SHALL 放 `*Consts` 顶层类（J1），判定 SHALL 复用 `NpcUtils` 既有配置入口，
  SHALL NOT 在 `SightNotifyService` 内重写配置解析。

## 源码定位

C++ / 配置（只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `SceneServer/SSBattleMgr/SSNPC.cpp` | `:478-493` | `OnAppearInSight` 门禁 + 三个无条件状态快照 |
| `SceneServer/SSBattleMgr/SSNPC.cpp` | `:495-503` | `OnDisappearInSight` 建筑直接 return |
| `SceneServer/SSBattleMgr/SSNPC.cpp` | `:505-509` | `IfNotNeedSynSight` 定义 |
| `SceneServer/SSBattleMgr/SSNPC.h` | `:50-54` | `IfNPC_Building` 即 `eNPCCate==3` |
| `SceneServer/SSBattleMgr/SSGameUnit.cpp` | `:991-1016` | `SendAppearMsg` 组 GOAppear 不设 `obj_type` |
| `SceneServer/SSBattleMgr/SSBattle_Scene.cpp` | `:22-41` | `LoadMapConfigNpc` → `AddNPC` |
| `SceneServer/SSBattleMgr/SSHero.cpp` | `:2138` | 英雄 `SendAppearMsg` 传 `m_cpsHeroCfg->eOT` |
| `CommonCPlus/Include/FBAll_Const.h` | `:1103-1131` / `:1113-1114` | `eNPCCate_Building` 与 `eNPCChild_Summon(20)` / `eNPCChild_Summon_End(30)` |
| `conf/CSBattleMgr/MapObjCfg.xml` | `un32MapID=1001` 14 条 | 每条 `ReplaceID` 与 `un32ObjIdx` |
| `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml` | 14 个静态建筑 type | `eNpcType=3`、`eNpcChildType` ∈ {0,10,11,12,13} |

Unity（只读绝对路径根 `C:/lastWar/Server_2015021/unity_lastwar/`）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `CGLCtrl_GameLogic_MsgHandler.cs` | `:3124-3196`（`:3151-3156`） | `OnNetMsg_NotifyGameObjectAppearCoroutine` 按 `obj_type_id` 走 `CreateEntityModel` |
| `EntityManager.cs` | `:195-210` | 拼 `Monsters/` + `ModelName`（`NpcManager.GetModeName`） |
| `GameObjectPool.cs` | `:104-124` | `loadImmediate` 返回 null 时打印 `can not find the resource` |

Java 落点（`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`）：

| 文件 | 行号 | 语义 |
| --- | --- | --- |
| `config/UnitCfgConsts.java` | `:44` / `:47` | `NPC_CATE_CHILD_SUMMON=20` / `NPC_CATE_CHILD_SUMMON_END=30` |
| `gameobject/unit/NpcUtils.java` | `:131-136` | `isNotNeedSynSight(NPC)` |
| `sight/notify/SightNotifyService.java` | `:89` / `:164` / `:215` / `:254` / `:574-575` | 4 处组包过滤 + `isSightSyncSuppressed` |
| `sight/notify/BattleBuildingSightSyncTest.java`（测试） | 定向测试 | 14 个建筑 type 命中、召唤物/野怪/士兵不抑制、组包与快照、生产落点形态锁定 |

交叉引用：对照表 `08-Java迁移代码对照表.md` §37；订正段落
`details/02-Battle主循环-英雄初始CP与开局四条同步.md`、
`02-C++战斗状态机与Battle生命周期.md` §18；索引
`details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md`
的「订正追加登记（2026-12-06）：change `fix-battle-building-sight-sync`」；
活动 change `openspec/changes/fix-battle-building-sight-sync/` 的 `proposal.md` / `design.md` /
`specs/*.md` 有完整证据。change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本文不涉。
