# Design（排查笔记）

## 决定性实证一：SNPCCfg 配置下发（G2 坐实，2026-12-07 10:34）

用 classpath 覆盖启动（`java -cp "scene-server/target/classes;all-in-one-1.0.0-exec.jar"`）
+ 临时 `[DIAG_NPCCFG]` / `[DIAG_SKILLCFG]` 日志（已还原、工作区干净）抓真实 CS→SS 下发：

```text
[DIAG_NPCCFG] eOT=21004, skillList=[1150501, 0, 0, 0, 0], guardDist=1450, attackDist=1450, maxHP=2000
[DIAG_NPCCFG] eOT=21005, skillList=[1150601, 0, 0, 0, 0], guardDist=1450, attackDist=1450, maxHP=2000
[DIAG_SKILLCFG] skill=1150501 present=true, normalAttack=true
Load NPCCfg: ok=52 bad=0 total=52
Load NewSkillCfg: ok=268 bad=0 total=268
```

链路：`CsCfgFanoutService.sendNpcCfg:82-85`（`codec.encode(SNPCCfg)` → `NotifyNPCCfgList`, 16393）
→ `NotifyNPCCfgListHandler` → `UnitConfigManager.loadNpcCfgList:358-386`
→ `toNpcConfig:503-525`（`cfg.npcSkillList = src.skillList.clone()`、`cfg.guardDist = src.guardDist`、
`cfg.baseFp = toFightPropertyArray(src.baseFP)`）；`CsCfgManager.loadNpcCfg:174-205`
从 `NPCCfg.xml` 的 `un32SkillType1..5` / `n32GuardDist` / `n32AttackDist` 填充。
`SkillCfg_manager.xml` 的 1150501 是「箭塔A攻击」、`<bIfNormalAttack>1</bIfNormalAttack>`，
`SkillConfigManager.toSkillConfig` 明确 `cfg.setNormalAttack(src.ifNomalAttack)`。
⇒ `HeroAutoAttackUtils.resolveNormalAttackSkillId` 对 21004 返回 1150501，
**G2 不是根因**，本轮只把它做成回归门禁。

## 决定性实证二：建筑 AI 零攻击（G1）

- 运行日志 `AI xxx normalAttack(skill=...)` 473 条 / 60 个单位，
  **静态建筑 objGuid 1..14 命中 0 次**（21004/21005 对应 objIdx 4/5/9/10）。
- `AIConfigUtils.createBuildingDefault():84-92` 只设 `patrolRadius=0`、
  `canPatrol/canChase/canFlee=false`、`skillUseProbability=0.2`；
  `detectionRange=300`、`attackRange=150` 沿用 `AIConfigUtils:11-15` 默认值。
- `AiBehaviorService` 三处门禁都吃这两个值：
  `updateEnemiesInRange:180`（`range = config.getDetectionRange()`）、
  `selectTarget:284`（`maxLockRange = config.getAttackRange()`，因 `canChase=false`）、
  `executeCombat:714`（`distance > config.getAttackRange()` 直接 return）。
- C++ 对照：`CSSNPC::GetSight()`（`SSNPC.cpp:145-155`）返回 `n32GuardDist=1450`，
  `CSSNPC::LookForEnemy:225-300` 用 `FindAroundEmemy(this, pos, fGOSight, ...)`；
  `CSSAI_Building::HeartBeat`（`SSAI_Building.cpp:16-40`）在
  `m_pAttackSkill->IfSkillUsable()` 后取目标并 `Start()`。
  `NPCCfg.xml` 21004 `n32AttackDist=1450`、`n32GuardDist=1450`、技能 `1150501`。

⇒ Java 建筑只在 300 内收集敌人、150 内才攻击，对 1450 射程箭塔等于永不攻击。

## 实施设计

1. `BattleAiFactory.buildNpcConfig(NPC npc)`（`ai/factory/BattleAiFactory.java:37-50`）
  在 `BUILDING` 分支返回前调用新增私有 `applyBuildingRanges(AIConfigUtils config, NPC npc)`：
  - 经 `GameUnitUtils.getConfigLookup(npc)` 取 `BattleConfigLookup`，
    再 `getUnitConfig().getConfig(npc)` 取 `UnitConfig`（与
    `HeroAutoAttackUtils.resolveNormalAttackSkillId:56-68` 同一入口，不改 DI 装配）；
  - `guardDist > 0` → `config.setDetectionRange(guardDist)`；
  - `getBaseAttackDist() > 0` → `config.setAttackRange(getBaseAttackDist())`；
  - 配置缺失/为 0 时保留默认 300/150（对齐 C++「配置驱动」而非硬编码，且不改变其他策略）。
  - 不改 `AIConfigUtils`（默认配置类），不新增 static final 常量（`BattleAiFactory`
    声明 `InBattleService` 契约，J1）。
2. 非建筑（SOLDIER/WILD/DEFAULT）分支逐字不变，避免扩大范围。
3. 定向测试 `BattleBuildingAiRangeTest`：
  - 建筑 NPC + 带 1450 配置的 `UnitConfig` → `createForUnit(...).getConfig()` 的
    `detectionRange`/`attackRange` = 1450；
  - 非建筑 NPC 不受影响（仍为默认 300/150）；
  - 配置缺失/为 0 回退默认；
  - 源码锁：`CsCfgManager.loadNpcCfg` 的 `un32SkillType` 填充、
    `UnitConfigManager.toNpcConfig` 的 `npcSkillList` 赋值、
    `SkillConfigManager.toSkillConfig` 的 `setNormalAttack(src.ifNomalAttack)`、
    `HeroAutoAttackUtils` 的 NPC 分支（G2 回归保护）。
4. 真红验证后跑全量门禁与运行实证：注入 `CreateBattle` 后
  scene 日志 SHALL 出现建筑 objGuid 的 `AI <1..14> normalAttack(skill=1150...)`，
  gate 日志 SHALL 出现技能状态消息。

## 实施与验证（2026-12-07 收尾）

- 1.1 `BattleAiFactory.buildNpcConfig` 的 BUILDING 分支构造配置后调
  `applyBuildingRanges(config, npc)`：经 `GameUnitUtils.getConfigLookup(npc)` 取
  `UnitConfig`，`guardDist>0` → `setDetectionRange`，`getBaseAttackDist()>0` →
  `setAttackRange`；配置缺失/为 0 回退默认。非建筑分支逐字不变，未改 `AIConfigUtils`
  默认值、DI 装配与 `BattleSession`；未在声明 `InBattleService` 契约的类里新增
  static final 常量（J1）。
- 1.2 定向测试 `BattleBuildingAiRangeTest`（5 例）：建筑半径来自 NPCCfg、
  非建筑不受影响、配置缺失/为 0 回退、工厂接线源码锁、G2 配置链源码锁。
  测试用专用 typeId 91021/91022 隔离 `BattleSessions` 共享 `UnitConfigManager`
  单例（初次用 21004 曾牵连 `BattleObjectGuidExportTest`，已修）。
- 真红：注释 `applyBuildingRanges` 调用 → 1 例失败（1450→300）；累计变体
  （注释调用 + 两个 setter 改 300/150）→ 2 例失败后恢复重绿。
- 全量 `mvn test` 1799 例 0 失败；`check_all.py` 12 步全绿
  （encoding scanned=3183、hotswap-shape/layer-hygiene/java-size/docs 全 0）；
  `openspec validate --changes --specs` 166 passed 0 failed。
- 运行实证：classpath 覆盖启动 + 注入 `CreateBattle battleId=89400`。
  修复前（`battleId=89100/89200`）建筑 objGuid 1..14 的 `normalAttack` 命中 **0 次**；
  修复后 `AI 4 normalAttack(skill=1150501)` 5 次（21004 我方箭塔）、
  `AI 9 normalAttack(skill=1150601)` 10 次（21005 对方箭塔），
  技能 ID 与 NPCCfg 的 `un32SkillType1` 逐字一致；
  gate 日志出现 `UsingSkillState`(240) 1 次、`LastingSkillState`(241) 8 次，
  同时 55/47/48/49/235/129 正常下发。

## 待确认

- 客户端「我方箭塔未实例化」是否按 `n32Camp` / `ReplaceID` 过滤（G4，本轮不动）；
- C++ 每秒一次 AI 心跳 vs Java 每 tick AI tick 的节拍差异（总量等价性未逐句对抗验证）；
- 真机全流程联调由用户实证给出，本轮以定向测试 + 生产落点 + 运行实证替代，
  SHALL NOT 写成「真机全流程联调已通过」。
