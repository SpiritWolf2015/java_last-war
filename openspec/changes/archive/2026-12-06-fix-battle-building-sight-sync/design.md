# Design（排查笔记）

## 用户实证（决定性）

同一个 `lastWar_unityClinet.exe` 连 C++ 服务器，战斗场景箭塔正常显示；连 Java 服务器才不显示。
⇒ 客户端 `resources.assets` 内建筑模型/场景预置资源没问题，
上一轮「客户端 output 资源包缺 `Monsters/Jianta_B` / `Altar_B` prefab」的定性**错误**，
`can not find the resource` 是客户端被 Java 的错误 GOAppear 引导去动态创建本该场景预置的建筑。

## C++ 语义链（只读绝对路径）

- `SSBattle_Scene.cpp:22-41` `LoadMapConfigNpc`：`AddNPC(rsObjCfg.eObjTypeID, rsObjCfg.un32ObjIdx, ...)`。
- `conf/CSBattleMgr/MapObjCfg.xml` 的 `un32MapID=1001` 14 条，与
  `scene-server/src/main/resources/map/SS_MapObjConfig.xml` 的 MapID=1001 14 条
  （ObjIdx / ObjTypeId / Camp）逐条一致；C++ 侧多出 `ReplaceID` 字段：
  `JLTPS001`/`WLTPS001`（箭塔）、`JLBYPS001`/`WLBYPS001`（祭坛）、
  `JLZJDPS001`/`WLZJDPS001`（基地），`21002/21014/21015` 为 `0`。
- `SSGameUnit.cpp:991-1016` `SendAppearMsg` 组 GOAppear 且**不设** `obj_type` 字段；
  `SSNPC.cpp:482` 传 `m_cpsNPCCfg->eOT`，`SSHero.cpp:2138` 传 `m_cpsHeroCfg->eOT`。
- `SSNPC.cpp:478-493`：`OnAppearInSight` 仅在 `FALSE == IfNotNeedSynSight()` 时 `SendAppearMsg`，
  但 `SendHPMPMsg`、`GetCurBattle()->SyncState`、`CheckGUnitNPCICO` 无条件执行。
- `SSNPC.cpp:495-503`：`OnDisappearInSight` 在 `IfNotNeedSynSight()` 时直接 return。
- `SSNPC.cpp:505-509` / `SSNPC.h:50-54` / `FBAll_Const.h:1103-1131`：
  `IfNotNeedSynSight() = (eNPCCate == eNPCCate_Building 3)
  && eNPCCateChild != eNPCChild_Summon(20) && != eNPCChild_Summon_End(30)`。
- `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml` 实测 14 个 type：
  `21002 shop_2(cate3,child12)`、`21004 Jianta_A(3,13)`、`21005 Jianta_B(3,13)`、
  `21006 Base_A(3,11)`、`21007 Base_B(3,11)`、`21008 Altar_A(3,10)`、`21009 Altar_B(3,10)`、
  `21014 Quashuita_A(3,0)`、`21015 Quanshuita_B(3,0)` ⇒ 全部命中抑制门禁。

## Java 侧缺口

- `SightNotifyService.sendUnitsAppear` / `sendUnitsAppearToWatchers` 对 `validUnits`
  全量 `builder.addInfo(buildAppearInfo(unit))`，没有 C++ `IfNotNeedSynSight` 等价门禁；
  `sendUnitsDisappear` / `sendUnitsDisappearToWatchers` 同样全量组 `DisappearInfo`。
- `NpcUtils` 已有 `getNpcTypeConfig(NPC)` 与 `UnitCfgConsts.NPC_CATE_BUILDING=3`，
  但缺 summon 子类常量与抑制判定。
- `BattleService.bootstrapBattleWorldIfNeeded` 的批量 GOAppear 只含英雄，不受影响。
- 客户端 `CGLCtrl_GameLogic_MsgHandler.cs:3124-3196`：按 `obj_type_id` 走
  `NpcManager.CreateEntityModel`；`EntityManager.cs:195-210` 拼 `Monsters/` + `ModelName`
  （`NpcManager.GetModeName` = `ConfigReader.GetNpcInfo(id).NpcName`）；
  `GameObjectPool.cs:104-124` 在 `ResourcesManager.loadImmediate` 返回 null 时打印
  `can not find the resource`，`NetworkManager.DealWithMsg` 记 `Handle Error msgid: 12`。

## 实施设计

1. `UnitCfgConsts` 增 `NPC_CATE_CHILD_SUMMON = 20`、`NPC_CATE_CHILD_SUMMON_END = 30`
   （对齐 `FBAll_Const.h:1113-1114`，常量按 J1 放 `*Consts` 顶层类）。
2. `NpcUtils.isNotNeedSynSight(NPC)`：`cfg.npcCate == NPC_CATE_BUILDING`
   且 `npcCateChild` 非 20/30；配置缺失返回 false（不抑制）。
3. `SightNotifyService` 增私有 `isSightSyncSuppressed(GameUnit)`：
   `unit instanceof NPC npc && NpcUtils.isNotNeedSynSight(npc)`。
   - GOAppear builder 只 addInfo 未抑制单位；`validUnits` 保持全部，
     HPMP / HeroInfo / SummonLife / State / AltarIcon 快照继续按 C++ 下发。
   - `msg.getInfoCount() <= 0` 时跳过 GOAppear **但不再 return**，继续发快照。
   - `[SIGHT_APPEAR]` debug 日志只打印真正下发的单位。
   - `sendUnitsDisappear` / `sendUnitsDisappearToWatchers` 的 `objGuids` 只收未抑制单位。
4. 定向测试：抑制判定覆盖 14 个建筑 type 与非建筑/召唤物；
   `SightNotifyService` 组包不下发建筑 GOAppear、仍下发 HPMP 快照；
   DisappearInfo 不含建筑。真红验证后跑门禁与运行实证。
5. 订正：主 spec `battle-static-and-economy-sync` 的 D4；ss 知识库追加订正段落
   （按只增不改留档）。

## 实施复核（2026-12-06）

- 代码：`UnitCfgConsts` / `NpcUtils` / `SightNotifyService` 3 个生产文件；
  新增 `BattleBuildingSightSyncTest`（6 例）；订正既有
  `SightNewWatcherSnapshotTest.newWatcherShouldReceiveAltarIconSnapshotForExistingBuilding`
  的旧断言（原本锁定"建筑应发 GOAppear"的错误行为），改为 `assertFalse` 并保留
  `NotifyAltarBSIco` 快照验证（对齐 C++ `CheckGUnitNPCICO` 无条件调用）。
- 真红：抑制判定改恒 false + 4 处 `isSightSyncSuppressed` 门禁禁用
  ⇒ `Tests run: 6, Failures: 5`；恢复后重绿。
- 门禁：`check_all.py` 12 步 ALL CHECKS PASSED、`check_docs.py` violations=0、
  全量 `mvn test` 通过（订正既有测试后）。
- 运行实证（`python scripts/lastwar.py build` + `run`，注入 `battleId=89000`，
  gate `session=1037`）：实时取证 `[SIGHT_APPEAR]` 205 条，
  `objTypeId` 分布全为英雄 `100xx` 与野怪/小兵 `200xx`，
  **14 个建筑 type（21002/21004/21005/21006/21007/21008/21009/21014/21015）出现 0 次**；
  修复前 16:19 本局日志有 `objguid=1, objTypeId=21006`、`objguid=7, objTypeId=21009`
  等建筑下发记录。⇒ GOAppear 不再引导客户端动态创建场景预置建筑。
