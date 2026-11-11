# Proposal

## Why

change `verify-align-cpp-camp-semantics` 的对抗验证发现一处残余 C++ ↔ Java 偏差：C++ 吸附条件用
`CFunction::IfEnemy(怪物camp, 英雄camp)` 敌对判定（`SSAI_Hero.cpp:338`），而 Java 侧
`RobotAbsorbAction` / `RobotAbsorbingCondition` / `RobotHasCpForAbsorbCondition` /
`RobotMonsterTypeCondition` / `BattleSpecialActionAppService` 以「阵营常量 == 野怪标记」近似
（该标记已在本轮由 `CAMP_3` 等价替换为 `ALL_ENEMY`）。按 `.codebuddy/rules/移植文档沉淀规则.md`
规则 5，未对抗验证的偏差 SHALL 另开 change 登记，不静默放过；SceneServerAnalysis 三处
【待确认/残余偏差】段落亦指向本 change。

## What Changes

- 登记残余偏差与证据链，作为后续修正 change 的输入；**本 change 不改 Java 行为**。
- 规划把 5 处吸附 / 野怪判断改为按 `CampRelationService.isEnemy(target, hero)` 敌对判定对齐 C++，
  并补对抗测试与回归；明细与验收口径见 `tasks.md`。

## Capabilities

### New Capabilities

（无。本 change 为偏差登记与后续任务规划，不改系统可观察行为；`.openspec.yaml` 设置 `skip_specs: true`。）

### Modified Capabilities

（无。）

## Impact

- 只读外部源：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp:318-388`。
- 后续涉及 `scene-server/src/main/java/.../ai/robot/` 与 `battle/action/BattleSpecialActionAppService.java`。
- 触及 A6（完整复刻 C++ 语义）与 A9（外部源码只读）；无原则偏离。
