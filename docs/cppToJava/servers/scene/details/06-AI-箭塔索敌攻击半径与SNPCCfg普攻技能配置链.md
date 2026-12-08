---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-07
---

# 06 - AI：箭塔索敌攻击半径与 SNPCCfg 普攻技能配置链

> 本文沉淀 openspec change `fix-battle-building-ai-range`（已实施）的 C++ 语义、CS→SS 配置下发实证、
> Java 装配链与本轮落点。server token `ss`；C++ / 配置只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读根
> `C:/lastWar/Server_2015021/unity_lastwar/`，Java 根 `C:/lastWar/Server_2015021/java_last-war/`。
> C++ 行号 2026-12-07 经 ss 专用检索脚本（`SCANNED FILES 272 / 199 / 120 / 261`，均非空）、
> 通用脚本 `--server ss --regex`（`SCANNED FILES 261 / 432`，均非空）与 Read 逐段复核，
> 检索排除 `CommonCPlus/` 与 `ThirdFunc/`；Java 生产落点经 `git status --short` + 全库 grep 复核。

## 背景与范围

用户 #4「我在的阵营箭塔还是没有实例化出来，没看到有我方箭塔攻击」。上一轮已完成
C++ `SSAI_Building.cpp` / `SSNPC.cpp` / `MapObjCfg.xml` 14 条静态建筑与 Java
`BattleMapNpcManager` / AI 装配链 / 状态同步落点的考古，并把「建筑类 NPC 视野同步抑制」
（`IfNotNeedSynSight`）单独落了一轮。本轮把范围收窄到**服务端箭塔不攻击**这一条链：
先抓 SNPCCfg 下发实证坐实「普攻技能配置链」（G2）不是根因，再修「建筑 AI 半径」（G1）。

本文覆盖：`CSSNPC::GetSight` / `CSSNPC::LookForEnemy` / `CSSAI_Building::HeartBeat` 的
索敌与开火半径语义、`NPCCfg.xml` / `SkillCfg_manager.xml` / `MapObjCfg.xml` 的配置口径、
CS→SS 的 `SNPCCfg` → `UnitConfig` 全链、Java `BattleWorldLifecycleService` →
`BattleAiFactory` → `AiBehaviorService` 三处半径门禁，以及本轮 `applyBuildingRanges` 落点。

本文不覆盖：建筑类 NPC 视野同步抑制与 GOAppear 门禁
（`details/07-视野系统-建筑NPC视野同步抑制与IfNotNeedSynSight门禁.md`）、
静态建筑创建与 objGUID 三域口径
（`details/02-Battle主循环-静态建筑创建与祭坛兵刷新链.md`）、
AI 执行器与行为树总览（`details/06-AI-执行器与机器人行为树.md`）、
小兵/野怪/英雄 AI 主链、`SkillOutDist` 候选过滤与自动普攻执行器
（`details/06-AI-SkillOutDist候选过滤与自动普攻执行器.md`）、
CS→SS 配置下发 payload 编码与 msgpack 化
（`servers/common/details/01-消息与线程模型-CS到SS配置下发payload编码与msgpack化.md`）。

## 结论摘要

1. C++ 建筑索敌半径**来自配置而非 AI 常量**：`CSSNPC::GetSight()`
   （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.cpp:148-161`）
   在 `m_n32BelongPoint > 0` 时返回 `GetPursueDist()`，否则返回
   `m_cpsNPCCfg->n32GuardDist`（`:160`）；`CSSNPC::LookForEnemy`（`:225-316`）在
   `:233` 取 `fGOSight = GetSight()`，`:241` 用
   `FindAroundEmemy(this, GetCurPos(), fGOSight, ...)` 收集候选。
2. `CSSAI_Building::HeartBeat`（`SSAI_Building.cpp:16-41`）没有独立的距离判定：
   `m_pAttackSkill == NULL` 直接 return，`IfSkillUsable() == eNormal` 后
   `LookForEnemy(NULL, 0, FatherHeroGUID>0)` 取目标，命中则
   `pcTarGU = pEnemy` 并 `Start()`。**射程完全由 `GetSight()` 与技能准入决定**。
3. 配置实证：`conf/CSBattleMgr/NPCCfg.xml:1246-1299` 的 21004（箭塔A，`eCamp=1`）为
   `n32AttackDist=1450` / `n32GuardDist=1450` / `n32MaxHP=2000` /
   `un32SkillType1=1150501`；`:1300-1350` 的 21005（箭塔B，`eCamp=2`）为
   1450 / 1450 / `un32SkillType1=1150601`。
   `conf/CSBattleMgr/NewSkill/SkillCfg_manager.xml:950-984` 的 1150501 是「箭塔A攻击」、
   `<bIfNormalAttack>1</bIfNormalAttack>`、`<n32CoolDown>1300</n32CoolDown>`。
4. `conf/CSBattleMgr/MapObjCfg.xml` 的 `un32MapID=1001` 共 **14 条**静态对象、
   `un32ObjIdx=1..14`：21004 在 objIdx 4/5（`n32Camp=1`，`ReplaceID=JLTPS001`），
   21005 在 objIdx 9/10（`n32Camp=2`，`ReplaceID=WLTPS001`），与 Java
   `scene-server/src/main/resources/CSBattleMgr/MapObjCfg.xml` 的 14 条逐条一致。
5. **G2 不是根因**（2026-12-07 10:34 决定性实证）：classpath 覆盖启动抓真实 CS→SS 下发，
   `[DIAG_NPCCFG] eOT=21004, skillList=[1150501, 0, 0, 0, 0], guardDist=1450,
   attackDist=1450, maxHP=2000`、21005 同构为 1150601，
   `[DIAG_SKILLCFG] skill=1150501 present=true, normalAttack=true`，
   `Load NPCCfg: ok=52 bad=0 total=52` / `Load NewSkillCfg: ok=268 bad=0 total=268`。
   `HeroAutoAttackUtils.resolveNormalAttackSkillId` 对 21004 可解析出 1150501。
6. **根因 G1**：修复前运行日志 `AI xxx normalAttack(skill=...)` 共 473 条 / 60 个单位，
   **静态建筑 objGuid 1..14 命中 0 次**。`AIConfigUtils.createBuildingDefault()`
   （`:84-93`）只设 `patrolRadius=0` / `canPatrol=canChase=canFlee=false` /
   `skillUseProbability=0.2`，`detectionRange=300` / `attackRange=150` 沿用
   `AIConfigUtils:11-15` 默认值；`AiBehaviorService` 三处门禁都吃这两个值
   ⇒ Java 建筑只在 300 内收集敌人、150 内才攻击，对 1450 射程箭塔等于永不攻击。
7. 本轮落点：`BattleAiFactory.buildNpcConfig` 的 `BUILDING` 分支在
   `AIConfigUtils.createBuildingDefault()` 后调新增私有
   `applyBuildingRanges(config, npc)`，经 `GameUnitUtils.getConfigLookup(npc)`
   取 `UnitConfig`，`guardDist>0` → `setDetectionRange(guardDist)`，
   `getBaseAttackDist()>0` → `setAttackRange(getBaseAttackDist())`；
   配置缺失/为 0 回退默认。非建筑分支逐字不变，未改 `AIConfigUtils` 默认值、
   未改 DI 装配、未新增 `static final` 常量（`BattleAiFactory` 声明 `InBattleService`
   契约，J1）。

## 关键类与职责

| 侧 / 类 | 职责 |
| --- | --- |
| C++ `CSSNPC::GetSight`（`SSNPC.cpp:148-161`） | NPC 视野半径：`m_n32BelongPoint > 0` → `GetPursueDist()`，否则 `m_cpsNPCCfg->n32GuardDist` |
| C++ `CSSNPC::LookForEnemy`（`SSNPC.cpp:225-316`） | 以 `GetSight()` 为半径 `FindAroundEmemy`，按仇恨等级优先、无旧目标时按最近距离挑目标；`maxDist > 0` 时另有平方距离上限 |
| C++ `CSSAI_Building::HeartBeat`（`SSAI_Building.cpp:16-41`） | 建筑 AI 心跳：无普攻技能 return；`IfSkillUsable()` 后取目标并 `Start()`，`Start()` 失败返回 `rst` 等下一次心跳 |
| C++ `CSSNPC::LoadNPCCfg`（`SSNPC.cpp:113-145`） | 由 `cpsCfg->bIfNomalAttack` 挑 `m_pNormalAttackSkill`；`IfNPC_Building()` → `new CSSAI_Building(this)`，`SetNormalAttackSkill` + `SetAI` |
| C++ `CSSGameUnit::OnGameUnitHeartBeat`（`SSGameUnit.cpp:83-105`） | `:99-100` 每单位心跳调 `m_pAI->HeartBeat`，是 AI 链上游 |
| Java `CsCfgManager.loadNpcCfg`（`central-server/.../config/cs/CsCfgManager.java:162-214`） | 从 `NPCCfg.xml` 填 `SNPCCfg`：`guardDist`（`:179`）、`baseFP.attackDist`（`:184`）、`un32SkillType1..5`（`:202-204`）、`maxHP`（`:191`） |
| Java `CsCfgFanoutService.sendNpcCfg`（`central-server/.../config/cs/CsCfgFanoutService.java:80-85`） | `codec.encode(SNPCCfg)` → `NotifyNPCCfgList`（msgId=16393）下发 SS |
| Java `UnitConfigManager.loadNpcCfgList` / `toNpcConfig`（`scene-server/.../config/UnitConfigManager.java:358-386` / `:504-531`） | 解码并转 `UnitConfig`：`cfg.guardDist = src.guardDist`（`:518`）、`cfg.baseFp = toFightPropertyArray(src.baseFP)`（`:521`）、`cfg.npcSkillList = src.skillList.clone()`（`:525`） |
| Java `SkillConfigManager.toSkillConfig`（`scene-server/.../config/SkillConfigManager.java:397-421`） | `cfg.setNormalAttack(src.ifNomalAttack)`，1150501 因此为普攻技能 |
| Java `BattleMapNpcManager.loadMapConfigNpc`（`scene-server/.../battle/manager/BattleMapNpcManager.java:220-279`） | 按 `MapObjCfg` 的 `objIdx` 生成 `objGuid` 并 `createStaticNpc`，14 条静态建筑入场 |
| Java `BattleWorldLifecycleService`（`scene-server/.../battle/world/BattleWorldLifecycleService.java:99-101`） | `:100` `unit.setAiController(effectChain.getAiFactory().createForUnit(unit))`，AI 装配入口 |
| Java `BattleAiFactory`（`scene-server/.../ai/factory/BattleAiFactory.java`） | `createForUnit:30-35` → `buildNpcConfig:37-54` → `applyBuildingRanges:60-77`，本轮唯一生产改动点 |
| Java `AiBehaviorService`（`scene-server/.../ai/AiBehaviorService.java`） | `heartBeat:135` 驱动 `updateEnemiesInRange:159` / `updateThreatTable` / `selectTarget:270` / `processStateMachine` / `executeAction`；普攻日志在 `:1001` |
| Java `SkillStateSyncSystem`（`scene-server/.../battle/system/SkillStateSyncSystem.java:50`、`:183-218`） | 进入技能状态后组 `UsingSkillState` / `LastingSkillState` 下发，攻击表现的落点 |

## 核心函数与调用链（主链）

**C++ 建筑开火主链**（入口 → 中间节点 → 出口效果）：

```text
CSSGameUnit::OnGameUnitHeartBeat (SSGameUnit.cpp:83-105, :99-100)
  → CSSAI_Building::HeartBeat (SSAI_Building.cpp:16-41)
      m_pAttackSkill == NULL → return eNormal
      m_pAttackSkill->IfSkillUsable() == eNormal
        → CSSNPC::LookForEnemy(NULL, 0, FatherHeroGUID>0) (SSNPC.cpp:225-316)
            → CSSNPC::GetSight (SSNPC.cpp:148-161) = n32GuardDist = 1450
            → CSSBattle::FindAroundEmemy(this, GetCurPos(), fGOSight, ...) (SSNPC.cpp:241)
            → 仇恨等级 / 最近距离挑 pcPriorTarget (:252-313)
        → pcTarGU = pEnemy; m_pAttackSkill->Start() (:31-32)
```

**CS→SS 配置下发主链（G2 坐实）**：

```text
NPCCfg.xml (C++ 原件与 Java 资源同名同值)
  → CsCfgManager.loadNpcCfg:162-214 → SNPCCfg（guardDist / baseFP.attackDist / skillList[5] / maxHP）
  → CsCfgFanoutService.sendNpcCfg:80-85（codec.encode → NotifyNPCCfgList, msgId=16393）
  → NotifyNPCCfgListHandler
  → UnitConfigManager.loadNpcCfgList:358-386
  → UnitConfigManager.toNpcConfig:504-531（guardDist / baseFp / npcSkillList）
  → UnitConfigManager 按 npcTypeId 注册，供 getUnitConfig().getConfig(npc) 查询
SkillCfg_manager.xml → SkillConfigManager.toSkillConfig:397-421（normalAttack=true）
  → HeroAutoAttackUtils.resolveNormalAttackSkillId:52 → 21004 = 1150501
```

**Java 建筑 AI 装配与半径门禁主链**：

```text
BattleMapNpcManager.loadMapConfigNpc:220-279（14 条静态 NPC，objGuid 按 objIdx）
  → BattleWorldLifecycleService:99-101 → BattleAiFactory.createForUnit:30-35
      → buildNpcConfig:37-54（resolveAiKind == BUILDING）
          → AIConfigUtils.createBuildingDefault():84-93（默认 300/150、不追击）
          → applyBuildingRanges:60-77（本轮新增，取 UnitConfig 覆盖 1450/1450）
      → new AiBehaviorService(owner, config)
  → BattleUnitCombatService.heartBeat:855，NPC 分支 :936-941 调 ai.heartBeat
  → AiBehaviorService.heartBeat:135
      → updateEnemiesInRange:159（:180 range = getDetectionRange()）
      → selectTarget:270（:284 maxLockRange = getAttackRange()，因 canChase=false）
      → processStateMachine → executeCombat:698（:714 distance > getAttackRange() 直接 return）
      → normalAttack 技能状态（:977-1001）→ SkillStateSyncSystem.syncIfNeeded:50
```

## 算法语义 / 技术细节

- **`GetSight` 的配置驱动语义**：`SSNPC.cpp:148-161` 先判 `m_cpsNPCCfg == NULL` 返回 0，
  再判 `m_n32BelongPoint > 0` 返回 `GetPursueDist()`，最后返回 `n32GuardDist`。
  建筑 21004/21005 的 `n32PursueDist=0`、`n32GuardDist=1450`，因此索敌半径 1450。
  `LookForEnemy` 的 `maxDist` 参数建筑链路传 0（`SSAI_Building.cpp:27`），
  故 `:292-295` 的 `distHoh > (maxDist + collideRadius)^2` 二次上限不生效，
  实际半径就是 `fGOSight`。**C++ 没有独立的「攻击半径」字段参与建筑选敌**，
  `n32AttackDist` 进入 `SSGUParameterMgr.cpp:68` 的 `eEffectCAte_AttackDist` 基础属性组，
  本轮 Java 用它覆盖 `attackRange` 是「按 NPCCfg 配置驱动」的等价实现，而非逐句复制。
- **建筑 AI 的目标过滤**：`SSAI_Building.cpp:25-27` 的注释与实参
  `m_pcMasterGU->GetFatherHeroGUID() > 0 ? TRUE : FALSE` 表明「召唤建筑对野怪有攻击，
  箭塔无攻击」；`LookForEnemy:261-264` 在 `ifChooseWildMonster == FALSE` 时跳过
  `IfWildNPC() && GetBelongAltar() <= 0` 的野怪。本轮 Java 只改半径，未动目标过滤。
- **`AIConfigUtils` 默认值与三处门禁**：`AIConfigUtils.java:11-15` 默认
  `detectionRange=300.0f` / `attackRange=150.0f`；`createBuildingDefault():84-93`
  不覆盖这两个字段。`AiBehaviorService:180` 用 `Math.max(0f, getDetectionRange())`
  收集敌人、`:257` 用 `getDetectionRange()/distance` 加权威胁；`:284` 因
  `isCanChase()==false` 取 `maxLockRange = getAttackRange()`，
  `:294` 要求 `getDistance(owner, enemy) <= maxLockRange`；`:714` 要求
  `distance > getAttackRange()` 直接 return。**三处都与 1450 配置脱节即为 G1**。
- **14 条静态建筑与半径口径**：`conf/CSBattleMgr/MapObjCfg.xml` 的 `un32MapID=1001`
  共 14 条，`un32ObjIdx=1..14`；21004（objIdx 4/5，`n32Camp=1`，
  `ReplaceID=JLTPS001`）、21005（objIdx 9/10，`n32Camp=2`，`ReplaceID=WLTPS001`）。
  Java 侧同名资源 14 条逐条一致，`BattleMapNpcManager.loadMapConfigNpc:240` 用
  `space.nextStaticNpcObjGuid(cfg.objIdx())` 生成 objGuid，故运行日志里
  「静态建筑 objGuid 1..14」与配置 objIdx 一一对应（另有 battleId 高位，见既有
  objGUID 三域口径文档）。
- **G2 决定性实证数据**（临时 `[DIAG_NPCCFG]` / `[DIAG_SKILLCFG]` 日志已还原、
  工作区干净）：`[DIAG_NPCCFG] eOT=21004, skillList=[1150501, 0, 0, 0, 0],
  guardDist=1450, attackDist=1450, maxHP=2000`；21005 为 1150601 同构；
  `[DIAG_SKILLCFG] skill=1150501 present=true, normalAttack=true`；
  `Load NPCCfg: ok=52 bad=0 total=52`、`Load NewSkillCfg: ok=268 bad=0 total=268`。
  `SkillCfg_manager.xml:950-984` 的 1150501 为「箭塔A攻击」、
  `bIfNormalAttack=1`、`n32CoolDown=1300`、`bIfAffectBuilding/Hero/Monster=1`。
  ⇒ 普攻技能配置链完全可用，`HeroAutoAttackUtils.resolveNormalAttackSkillId`
  对 21004 返回 1150501；本轮只把它做成源码锁/契约测试回归门禁。
- **本轮落点的边界**：`BattleAiFactory.applyBuildingRanges:60-77`
  先 `GameUnitUtils.getConfigLookup(npc)`，`lookup == null`、
  `lookup.getUnitConfig() == null`、`getConfig(npc) == null` 均原样返回默认配置；
  `guardDist > 0` 才 `setDetectionRange`，`getBaseAttackDist() > 0` 才
  `setAttackRange`；与 `HeroAutoAttackUtils.resolveNormalAttackSkillId:56-68`
  用同一个配置查询入口，不改 DI 装配、不新增全局反查表。
- **分层约束**：`BattleSession` 仍只做线程边界 + 系统装配 + 薄 facade；
  半径覆盖逻辑集中在 per-battle 工厂 `BattleAiFactory`，
  该类声明 `InBattleService` 契约（J1），故未在类里新增 `static final` 常量。

## 为什么这样设计

- C++ 把索敌半径放在 `NPCCfg.n32GuardDist` 由 `GetSight()` 统一提供，
  而不是在 `CSSAI_Building` 里写死常量：同一套 `LookForEnemy` 可被
  `CSSAI_Soldier` / `CSSAI_Wild` / `CSSAI_Hero` 复用，箭塔与召唤建筑只靠配置区分射程。
- `CSSAI_Building::HeartBeat` 极薄（无普攻技能 return、技能可用时取目标并 `Start()`），
  因为「技能是否可用 / 冷却 / 施法距离」属于技能系统职责，AI 只负责选目标；
  `Start()` 返回非 `eNormal` 时把 `rst` 传出去等下一次心跳，避免失败态卡死。
- Java 本轮选择「在工厂装配时把配置值写进 `AIConfigUtils`」而不是改
  `AIConfigUtils.createBuildingDefault()` 默认值或新增常量：默认值被其它策略共享，
  改默认值会波及小兵/野怪/英雄；配置缺失时回退默认也保留了既有行为。
- 先坐实 G2 再修 G1 是为了避免把「建筑不攻击」误判成配置下发缺失，
  进而去改 `CsCfgFanoutService` / `UnitConfigManager` / `SkillConfigManager`
  这条本已正确的链；G2 用源码锁固定为后续回归门禁。

## 优点 / 局限 / 坑点

- 优点：改动面只有 `BattleAiFactory` 一个生产文件 + 一个定向测试；
  非建筑分支逐字不变，半径值始终来自 NPCCfg，配置改了无需改 Java 常量。
- 局限：`detectionRange` 取 `guardDist`、`attackRange` 取 `baseFp.attackDist` 是
  C++ `GetSight` + `eEffectCAte_AttackDist` 的等价映射，不是逐字段复制；
  C++ `GetSight` 的 `m_n32BelongPoint > 0 → GetPursueDist()` 分支在
  `applyBuildingRanges` 没有对应实现（本轮只处理建筑，见【待确认】）。
- 坑点一：静态建筑 objGuid 带 battleId 高位，直接用 `1..14` 去匹配日志时须先剥高位；
  既有 objGUID 三域口径文档已详述，本文不重复。
- 坑点二：测试若直接用真实 typeId 21004/21005 会污染 `BattleSessions` 共享的
  `UnitConfigManager` 单例（首轮曾牵连 `BattleObjectGuidExportTest` 失败），
  本轮定向测试改用专用 typeId 91021/91022 隔离。
- 坑点三：`SkillStateSyncSystem` 只在 AI 真进入技能状态后才有
  `UsingSkillState` / `LastingSkillState` 可下发；仅把半径放宽但技能未 `Start()`，
  客户端仍看不到攻击表现。
- 坑点四：C++ `SSNPC.cpp:265-284` 有 `eNPCChild_NPC_Per_AtkBuilding` /
  `eNPCChild_NPC_Per_Bomb` 的优先目标特例，本轮 Java 未对齐也未验收。

## Java 迁移提示

- 建筑 AI 半径 SHALL 来自 NPCCfg 下发后的 `UnitConfig`（`guardDist` /
  `getBaseAttackDist()`），SHALL NOT 用 `AIConfigUtils` 的 300/150 默认值兜底当作最终值；
  配置缺失/为 0 才回退默认。
- 装配点保持在 `BattleWorldLifecycleService:99-101` → `BattleAiFactory`，
  不要在 `AiBehaviorService` 运行时反复查配置，也不要改三处门禁的比较符。
- `HeroAutoAttackUtils.resolveNormalAttackSkillId` 与 `applyBuildingRanges`
  SHALL 共用 `GameUnitUtils.getConfigLookup(npc)` 这一入口，保持配置来源单一。
- 保持 J1：`BattleAiFactory` 实现 `InBattleService`，不在该类新增 `static final`
  常量；`BattleSession` 维持薄 facade；虚拟线程仍统一走 `VirtualExecutors`。
- G2 配置链（`CsCfgManager` → `CsCfgFanoutService` → `NotifyNPCCfgListHandler` →
  `UnitConfigManager` → `SkillConfigManager` / `HeroAutoAttackUtils`）本轮未改，
  SHALL 以源码锁测试保护，后续不要因「箭塔不打人」重复改动它。

## 本轮验证与运行实证

- 代码实证：`git status --short` + 全库 grep 确认生产落点
  `scene-server/.../ai/factory/BattleAiFactory.java` 的 `buildNpcConfig` /
  `applyBuildingRanges` 存在且被 `createForUnit` 调用；
  `AIConfigUtils` 默认值、DI 装配、`BattleSession` 均未改。
- 定向测试 `scene-server/src/test/.../ai/factory/BattleBuildingAiRangeTest.java`（5 例）：
  建筑半径来自 NPCCfg（1450/1450）、非建筑不受影响、配置缺失/为 0 回退默认、
  工厂接线源码锁、G2 配置链源码锁；用专用 typeId 91021/91022 隔离共享单例。
- 真红：注释 `applyBuildingRanges` 调用后 1 例失败（1450→300），累计变体
  （注释调用 + 两个 setter 改 300/150）2 例失败后恢复重绿。
- 门禁：全量 `mvn test` 1799 例 0 失败；`check_all.py` 12 步全绿
  （encoding scanned=3183、hotswap-shape / layer-hygiene / java-size / docs 全 0）；
  `openspec validate --changes --specs` 166 passed 0 failed。
- 运行实证（数值取自归档 `openspec/changes/archive/2026-12-07-fix-battle-building-ai-range/design.md`
  「实施与验证（2026-12-07 收尾）」，非本轮 doc-syncer 自行推断）：
  classpath 覆盖启动 + 注入 `CreateBattle battleId=89400`。修复前
  （`battleId=89100/89200`）建筑 objGuid 1..14 的 `normalAttack` 命中 **0 次**；
  修复后 `AI 4 normalAttack(skill=1150501)` 5 次（21004 我方箭塔）、
  `AI 9 normalAttack(skill=1150601)` 10 次（21005 对方箭塔），技能 ID 与
  `un32SkillType1` 逐字一致；gate 日志出现 `UsingSkillState`(240) 1 次、
  `LastingSkillState`(241) 8 次，同时 55/47/48/49/235/129 正常下发。
- 本轮 doc-syncer 只做结论回写：未改 Java 代码、未改 openspec change 产物、
  未 commit、未归档 change。

## 【待确认】（规则 5，不写成确定结论）

1. **AI 心跳节拍差异**：C++ `CSSGameUnit::OnGameUnitHeartBeat`
   （`SSGameUnit.cpp:83-105`，`:99-100` 调 `m_pAI->HeartBeat`）与 Java
   `BattleUnitCombatService.heartBeat:855` → `:941 ai.heartBeat` →
   `AiBehaviorService.heartBeat:135` / `HeroAiStateUtils:253` 的 100ms AI tick
   与 accumulator 口径差异；归档 design.md 记为「C++ 每秒一次 AI 心跳 vs
   Java 每 tick AI tick 的节拍差异」，本轮未做逐帧对抗验证，
   SHALL NOT 写成「节拍已对齐」。
2. **客户端「我方箭塔未实例化」是否按 `n32Camp` / `ReplaceID` 过滤**（G4，
   本轮不动）：`MapObjCfg.xml` 的 14 条都带 `n32Camp` 与 `ReplaceID`
   （21004 `JLTPS001` / 21005 `WLTPS001`），Unity 侧如何按阵营与场景预置 ID
   选择模型未在本轮验收；本轮只修服务端攻击缺失，SHALL NOT 写成「客户端实例化已对齐」。
3. **真机全流程联调**：由用户实证给出；本轮以定向测试 + 生产落点 + 运行实证替代，
   SHALL NOT 写成「真机全流程联调已通过」。
4. **`SkillStateSyncSystem` 攻击表现下发需 AI 真进入技能状态**：本轮只放宽半径，
   `UsingSkillState` / `LastingSkillState` 的次数与技能状态机推进节奏未做对抗验证，
   SHALL NOT 写成「攻击表现已逐帧对齐 C++」。
5. **`GetSight` 的 `m_n32BelongPoint > 0 → GetPursueDist()` 分支**：Java
   `applyBuildingRanges` 恒取 `guardDist` / `getBaseAttackDist()`，
   对带归属点的 NPC（如祭坛兵）是否应改取 `pursueDist` 未验收；
   本轮只对 `NpcAiKind.BUILDING` 生效，不写成全 AI 已对齐。
6. **`n32AttackDist` → `attackRange` 的映射等价性**：C++ 把该值送入
   `SSGUParameterMgr.cpp:68` 的 `eEffectCAte_AttackDist` 属性组并参与技能准入，
   Java 直接用作 `AIConfigUtils.attackRange`；两条链在边界点上的一致性未逐句对抗验证。

## 越界发现（仅报告，doc-syncer 不改）

- 归档 `openspec/changes/archive/2026-12-07-fix-battle-building-ai-range/design.md`
  的 C++ 行号为近似值（`SSNPC.cpp:145-155` / `:225-300`、
  `SSAI_Building.cpp:16-40`），本轮按 `grep -n` + Read 实测为
  `SSNPC.cpp:148-161` / `:225-316`、`SSAI_Building.cpp:16-41`；
  `CsCfgManager.loadNpcCfg` 实测起于 `:162`（design 写 `:174-205` 为字段填充片段）。
  归档历史文字按「只增不改留档」SHALL NOT 修改，本文只记录实测口径。
- `SSNPC.cpp:265-284` 的 `eNPCChild_NPC_Per_AtkBuilding` / `eNPCChild_NPC_Per_Bomb`
  优先目标特例与 `SSNPC.cpp:292-295` 的 `maxDist` 二次上限，本轮 Java 未对齐；
  不属本轮范围，未动手改。
- `AIConfigUtils.createBuildingDefault():84-93` 的 `skillUseProbability=0.2`
  在 C++ `CSSAI_Building` 中无对应随机门禁（`IfSkillUsable()` 即可开火），
  属 Java 自造参数，本轮按「不改默认值」保留，未验收其影响。
- `BattleSessions` 共享 `UnitConfigManager` 单例导致的测试间污染是测试基建问题，
  本轮由主 agent 在测试中用专用 typeId 规避，doc-syncer 不改任何 Java 代码。

## 源码定位

**C++ / 配置原件（只读，绝对路径）**：

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Building.cpp:16-41`
  `CSSAI_Building::HeartBeat`；`SSAI_Building.cpp:8-14` 构造 `m_pcBuildingGU`；
  `SSAI_Building.h:25-37` 类声明。
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.cpp:113-145`
  `LoadNPCCfg` 的 AI 分型装配；`:148-161` `GetSight`；`:225-316` `LookForEnemy`。
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.cpp:83-105`
  `OnGameUnitHeartBeat`（`:99-100` AI 调用点）；
  `SSBattle.cpp:1244` / `SSBattle.h:384` `FindAroundEmemy`；
  `SSGUParameterMgr.cpp:68` `eEffectCAte_AttackDist` 基础属性组。
- `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/NPCCfg.xml:1246-1299`（21004）、
  `:1300-1350`（21005）；
  `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/NewSkill/SkillCfg_manager.xml:950-984`
  （1150501「箭塔A攻击」）；
  `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/MapObjCfg.xml`
  （`un32MapID=1001` 14 条，`un32ObjIdx=1..14`）。

**Java 落点（路径相对 `C:/lastWar/Server_2015021/java_last-war/`）**：

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/factory/BattleAiFactory.java:30-77`
  （`createForUnit` / `buildNpcConfig` / `applyBuildingRanges`，本轮唯一生产改动）。
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/AIConfigUtils.java:11-15`、`:84-93`；
  `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/AiBehaviorService.java:135`、
  `:159-180`、`:270-303`、`:698-714`、`:977-1001`。
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleWorldLifecycleService.java:99-101`；
  `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleMapNpcManager.java:220-279`；
  `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleUnitCombatService.java:855`、`:936-941`；
  `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/HeroAutoAttackUtils.java:52`、`:56-68`；
  `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/SkillStateSyncSystem.java:50`、`:183-218`。
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config/UnitConfigManager.java:358-386`、`:504-531`；
  `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config/UnitConfig.java:72`、`:118`；
  `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config/SkillConfigManager.java:397-421`。
- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/CsCfgManager.java:162-214`；
  `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/CsCfgFanoutService.java:80-85`、`:303-305`。
- `scene-server/src/main/resources/CSBattleMgr/MapObjCfg.xml`（14 条，与 C++ 原件一致）；
  `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml`；
  `central-server/src/main/resources/CSBattleMgr/NewSkill/SkillCfg_manager.xml`。
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/ai/factory/BattleBuildingAiRangeTest.java`
  （5 例定向测试）。
- change 结论：`openspec/changes/archive/2026-12-07-fix-battle-building-ai-range/` 的
  `proposal.md` / `design.md` / `tasks.md` / `specs/*.md`；归档与 delta spec 同步
  主 spec 由主 agent 单点执行，本文不涉。
