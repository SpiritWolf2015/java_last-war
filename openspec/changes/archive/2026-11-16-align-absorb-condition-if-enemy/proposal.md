# Proposal

## Why

change `verify-align-cpp-camp-semantics` 的对抗验证发现一处残余 C++ ↔ Java 偏差：C++ 吸附条件用
`CFunction::IfEnemy(怪物camp, 英雄camp)` 敌对判定（`SSAI_Hero.cpp:338`），而 Java 侧
`RobotAbsorbAction` / `RobotAbsorbingCondition` / `RobotHasCpForAbsorbCondition` /
`RobotMonsterTypeCondition` / `BattleSpecialActionAppService` 只以「阵营常量 == 野怪标记」近似
（该标记已由 `CAMP_3` 等价替换为 `ALL_ENEMY`）。按 `.codebuddy/rules/移植文档沉淀规则.md`
规则 5，未对抗验证的偏差 SHALL 另开 change 登记；本 change 承接该登记并完成对抗验证与修正。

本轮全库只读核对（不切片）：

- C++ `AskAbsorbMonster`（`SSAI_Hero.cpp:318-393`）判定链为 `IfPassitiveState` → `IfWildNPC()` +
  `!IsDead` → `bIfCanControl` → `CFunction::IfEnemy(怪物camp, 英雄camp)` → 等级 → 格子 → 重复类型 → CP。
- `IfWildNPC()` 是 NPC 配置分类 `eNPCCate_WideAnimal`（`SSNPC.h:56-60`），**不是阵营判断**；
  `IfEnemy` 是其上的**附加**敌对校验，且只在服务端 `AskAbsorbMonster` 出现，4 个行为树条件
  （`SSBTreeAct_Absorb` / `SSBTreeCon_MonsterType` / `SSBTreeCon_HasCpForAbsorb` / `SSBTreeCon_Absorbing`）
  只用 `IfWildNPC()` / `IfAbsorbing()`。
- `IfEnemy(ALL_ENEMY, 英雄 1..6)` 恒 true（`-1 % 2 = -1`），故 C++ 敌对校验对真野怪是恒真冗余层。
- Java 5 处吸附判断全部能取得英雄单位；`BattleUnitEventBridgeService.shouldCountLastHit`（:306）
  对应 `SSNPC.cpp:359` 的 LastHit 统计，与吸附 / `IfEnemy` 无关。

按用户拍板的口径 A：保留既有野怪标记（对齐 C++ `IfWildNPC()` 的 Java 近似），**追加**敌对校验
（对齐 C++ `IfEnemy`），完整复刻两层；不把「野怪标记」替换成敌对判定——否则会放行与英雄敌对
却非野怪的 NPC（敌方士兵 / 祭坛兵），与 C++ 语义相反。

## What Changes

- 5 处吸附 / 野怪条件在既有 `instanceof NPC` / `isDead()` / `camp == ALL_ENEMY` / `getBelongAltar()`
  之后**追加** `CampRelationService.isEnemy(target, hero)` 敌对校验，对齐 C++ `IfWildNPC()` +
  `CFunction::IfEnemy` 两层；`BattleUnitEventBridgeService.shouldCountLastHit` 保持不动。
- 现有战斗配置下追加的校验对野怪恒 true，**系统可观察行为不变**；但把「野怪约束仍在」固化为
  delta spec 契约，防止未来回退成「仅以敌对判定替代野怪标记」。
- 补对抗测试：野怪（ALL_ENEMY）× 各英雄 camp 恒放行、非野怪的敌对 NPC（CAMP_2/4/6）仍被拒、
  同奇偶 / ALL_PEACE 边界；三级回归。
- 不改 C++ 语义、不改协议 / 线格式 / 线程模型；`bIfCanControl` / 等级 / 格子 / CP 等其它判定链
  不在本 change 范围（Java 侧无对应入口）。

## Capabilities

### New Capabilities

- `absorb-monster-target-check`: 吸附野怪目标的两层判定契约——野怪标记（对齐 C++ `IfWildNPC()` 的
  Java 近似）与敌对关系（对齐 C++ `CFunction::IfEnemy`）并列生效，任一层不满足即拒绝。

### Modified Capabilities

（无。）

## Impact

- **代码**：`scene-server/.../ai/robot/` 4 个 Condition/Action 与
  `battle/action/BattleSpecialActionAppService.java`；对抗测试。
- **只读外部源**：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp:318-393`、
  `SSNPC.h:56-60`、`SSBTreeCon_MonsterType.cpp:20`、`SSBattle_Scene.cpp:350`、
  `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:2935`（A9）。
- **行为**：现有战斗配置下判定结果不变（追加校验恒真）；相对「仅敌对判定」的替换口径，明确拒绝
  非野怪的敌对 NPC，与 C++ 一致。
- **架构原则 / 项目约束**：触及 A6（完整复刻 C++ 语义）与 A9（外部源码只读）；不触及 A1-A5 / A7-A8 红线，
  无原则偏离。
- **C++ 语义**：对齐既有 C++ 判定，无新 C++ 语义变更；结论按移植文档沉淀规则回写 SceneServerAnalysis。
