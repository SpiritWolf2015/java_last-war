# Proposal

## Why

批 3b（`pojo-anemia-gap-audit`）把阵营判定迁入 `CampRelationService` 时发现：Java 判定为「不同阵营即敌对 + ALL_ENEMY 特判」，而 C++ 原型 `CFunction::IfEnemy`（`C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:2935`）为「0 / 相同 / 同奇偶分组不敌对」。当时按「行为不变」原则逐句迁移，把差异标为【待确认】，并在归档 change 与 `SceneServerAnalysis` 三处登记。按 A6（移植以完整复刻 C++ 语义为目标），该差异必须经对抗验证后决定是否修正；本 change 承接该开放项。

## What Changes

- 产出 C++ ↔ Java 阵营判定的对抗验证结论：差异是否在实际战斗中暴露、涉及哪些 camp 取值组合与调用面。
- **BREAKING**：将阵营敌对 / 友方判定语义对齐 C++ 的奇偶分组规则；同奇偶不同阵营（如 `CAMP_1` 与 `CAMP_3`、`CAMP_2` 与 `CAMP_4`）由「敌对」改为「不敌对」。
- 新增 `camp-relation-semantics` capability，固化对齐后的判定契约、边界组合与验收场景。
- 销除 `SceneServerAnalysis` 三处【待确认】登记并回写对齐结论（含差异是否暴露的判定）。
- 不改协议 / 线格式、不改线程模型、不新增跨战斗全局结构；验证结论若为「差异不暴露且无害」，则只登记结论、不实施行为变更。

## Capabilities

### New Capabilities

- `camp-relation-semantics`: 阵营敌对 / 友方关系的判定语义，覆盖 `ALL_ENEMY(-1)` / `ALL_PEACE(0)` / `CAMP_1..6(1..6)` 全组合、null 兜底与单位级委托，对齐 C++ `CFunction::IfEnemy` 与 `CSSGameObject::IfEnemy`。

### Modified Capabilities

（无。既有 `battle-pojo-anemia-gap-closure` 的「迁移不改变行为」只约束迁移批次，本 change 是独立的语义对齐修正，不改其 requirement。）

## Impact

- **代码**：`scene-server/.../battle/space/CampRelationService.java`（`isEnemy` / `isAlly` 四个重载）、`gameobject/base/GameObjectCamp.java`（枚举常量不变），以及约 38 处生产调用面（AI 选敌 / 视野 `SightSystem` / 技能与效果命中 / 机器人条件 / 通知下发）。
- **测试**：`CampRelationServiceTest` 需补 `-1/0/1..6` 全组合对抗用例；相关选敌、视野、技能、机器人定向测试需回归。
- **只读外部源**：`C:/lastWar/Server_2015021/cpp_lastwar/`（`FBAll_Const.h`、`SSBattleMgr/stdafx.h`、`SSGameObject.cpp`、`SSBattle.cpp`、`SSAI_Hero.cpp` 等），仅 Read / Grep，不写入。
- **文档**：`docs/cppToJava/battle/SceneServerAnalysis/`（`details/10`、`08-Java迁移代码对照表.md` §23.2、`03-C++单位与伤害结算.md` 附录）的三处【待确认】销项。
- **架构原则 / 项目约束**：触及 **A6**（完整复刻 C++ 语义，正确性优先）与 **A9**（外部源码只读，引用绝对路径）。A8（线格式）、A1-A5、A7 不受影响，无原则偏离。
- **行为影响**：敌对判定结果变化会影响选敌、视野可见性、技能 / 效果命中与机器人 AI 决策，属有意修正而非回归；实施阶段须全量回归并按需联调。
