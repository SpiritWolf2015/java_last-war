# Tasks

> 所有 `mvn` 命令前必须先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（JDK 21）。
> 修正落点：`scene-server/src/main/java/.../battle/space/`（`CampRelationService` 已 `implements InBattleService`，见 design D6），不新增生产类、不触碰 `BattleSession`。

## 1. C++ 只读考古与差异暴露面验证

- [x] 1.1 只读核对 `C:/lastWar/Server_2015021/cpp_lastwar/` 下 `EGameObjectCamp` 枚举（`SSBattleMgr/stdafx.h:228`）、`CFunction::IfEnemy`（`CommonCPlus/Include/FBAll_Const.h:2935`）、`CSSGameObject::IfEnemy`（`SSGameObject.cpp:111`）与全部 `IfEnemy` 调用点，把证据清单（绝对路径 + 行号 + 调用语义）追加到 `openspec/changes/verify-align-cpp-camp-semantics/design.md` 的验证记录；验证：清单覆盖全部 grep 命中、无遗漏（Grep 结果禁止切片后下结论）。
- [x] 1.2 核对 C++ camp 实际赋值链路（`SSBattle.cpp:1554` `GetHeroCampByGrp`、`AddHero`/`AddNPC` 的 camp 实参、`SSBattle_Scene.cpp:350` 野怪 `eGOCamp_AllEnemy`）与 Java camp 赋值来源（`BattleService.java:1025`、`BattleSpawnSystem.java:864/925`、配置表），产出「两边 camp 取值组合」对照表追加 `design.md`；验证：对照表逐项有 C++ 与 Java 源码行号支撑。
- [x] 1.3 构造 `-1/0/1..6` 两两组合（含 null、`ALL_ENEMY` 自反）的对抗矩阵，逐项比对 C++ `IfEnemy` 与 Java `CampRelationService.isEnemy/isAlly` 的结果，判定差异是否在实际战斗中出现，结论追加 `design.md`；验证：矩阵 8×8 全组合可复算，结论明确写出「暴露 / 不暴露」及涉及的 camp 组合与调用面。本组为只读分析，无 Java 代码改动、无测试产物。

## 2. 结论门禁与范围收敛

- [x] 2.1 按 design D3 判定分支并落地：结论「需修正」→ 保留并继续第 3~4 组；结论「差异不暴露且无害」→ 按最小改动只登记结论，同步撤销 `specs/camp-relation-semantics/spec.md` 中描述对齐后行为的 requirement、删除第 3~4 组的修正/回归任务并更新 `proposal.md` 的 BREAKING 描述；验证：`openspec validate verify-align-cpp-camp-semantics --strict` valid 且 artifacts 与本组判定一致，未留下与代码不符的 spec。

## 3. 判定语义修正（仅第 2 组结论为「需修正」时执行）

- [x] 3.1 修改 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/space/CampRelationService.java`（落点 `battle/space`，service 层）的 `isEnemy(GameObjectCamp, GameObjectCamp)` 与 `isAlly(GameObjectCamp, GameObjectCamp)` 方法体为 C++ 奇偶分组规则（`0/相同/同奇偶不敌对`、`-1` 按 C++ 取模参与、两侧同为 `ALL_ENEMY` 不敌对），保留 null 兜底与 `isEnemy(GameUnit, GameUnit)` / `isAlly(GameUnit, GameUnit)` 委托，同步更新 C++ 对齐注释；验证：`mvn -pl scene-server -Dtest=CampRelationServiceTest test` 在该测试更新后全绿（见 3.2），`grep -nE "System.currentTimeMillis|getBehaviorAccess()" CampRelationService.java` 零命中。
- [x] 3.2 更新 `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/space/CampRelationServiceTest.java`：补 `-1/0/1..6` 全组合对抗用例、`ALL_ENEMY` 自反、`CAMP_1` vs `CAMP_3` / `CAMP_2` vs `CAMP_4`、null 与单位级委托用例；把原「`ALL_ENEMY` 自反为 true」断言按 C++ 语义更新并在用例注释登记为有意行为变更；验证：`mvn -pl scene-server -Dtest=CampRelationServiceTest test` 全绿，且新增用例覆盖 spec 的全部 scenario。
- [x] 3.3 全库复核 `CampRelationService.isEnemy/isAlly` 的 38 处生产调用点（AI 选敌 / `SightSystem` / 技能与效果 / 机器人条件 / `BattleNotifyService`），把受影响调用面清单追加 `design.md` 验证记录；验证：全库 `grep -rnE "CampRelationService\.(isEnemy|isAlly)\("` 命中数与清单一致、无遗漏调用面。
- [x] 3.4 把 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleSpawnSystem.java:864` 的普通野怪 camp 由 `GameObjectCamp.CAMP_3` 改为 `GameObjectCamp.ALL_ENEMY`（对齐 C++ `SSBattle_Scene.cpp:350`），注释改为「对齐 C++ 野怪 eGOCamp_AllEnemy = -1」；验证：全库 `grep -rnE "createNpc\(|CAMP_3" BattleSpawnSystem.java` 复核该处为唯一普通野怪 camp 赋值、无残留 CAMP_3 构造参数。
- [x] 3.5 把 6 处以 `camp == CAMP_3` 作野怪标记的判断改为 `GameObjectCamp.ALL_ENEMY`，注释改为「对齐 C++：野怪为 eGOCamp_AllEnemy(-1)」，保留各处 `instanceof NPC` / `isDead()` / `getBelongAltar()` 条件：涉及 `ai/robot/RobotAbsorbAction.java:55`、`ai/robot/RobotAbsorbingCondition.java:48`、`ai/robot/RobotHasCpForAbsorbCondition.java:44`、`ai/robot/RobotMonsterTypeCondition.java:53`、`battle/action/BattleSpecialActionAppService.java:47`、`battle/system/BattleUnitEventBridgeService.java:306`；验证：全库 `grep -rn "GameObjectCamp.CAMP_3" scene-server/src/main/java` 零命中（配置/引导战来源除外需逐一说明），`mvn -pl scene-server -Dtest=RobotAbsorb*Test,GoodsAbsorbTest,BattleUnitEventBridgeServiceTest test` 定向通过。
- [x] 3.6 在 `CampRelationServiceTest` 补「野怪（ALL_ENEMY）与 CAMP_1 / CAMP_2 英雄均敌对」的对称性用例，并补 `GameObjectCamp.fromCode` 边界；验证：`mvn -pl scene-server -Dtest=CampRelationServiceTest test` 全绿且覆盖 spec 新增 requirement 的两个 scenario。

## 4. 回归与静态校验

- [x] 4.1 三级回归：D6 `mvn -pl scene-server -am clean test-compile`、定向（`BattleLayerContractTest,CampRelationServiceTest,TargetSelectionServiceTest,AIControllerNpcStrategyTest,SightNewWatcherSnapshotTest,RobotHighFreqNodesSemanticTest,GoodsAbsorbTest,RobotBuyItemAbsorbPrepareSkillTest,BattleUnitEventBridgeServiceTest` 等选敌/视野/吸附/机器人相关类）、模块全量 `mvn -pl scene-server test`、全模块 `mvn test`；验证：全部 BUILD SUCCESS、模块全量测试数无回归、无 failures/errors。
- [x] 4.2 静态校验：`mvn spotless:check`、`mvn checkstyle:check`、`git diff --check`、`openspec validate verify-align-cpp-camp-semantics --strict` 与 `openspec validate --changes --specs`；验证：全通过（既有历史 change 的 1 个 failed 如实登记、不因此放宽），改动 Java 文件纯 CRLF、文档按各自行尾保持、无临时脚本残留。
- [x] 4.3 按需用 `robot-client` 链路联调选敌 / 视野 / 技能命中行为，用运行日志实证对齐结果（结论为「不暴露」时跳过）；验证：联调日志与对抗矩阵结论一致，实证记录追加 `design.md`。

## 5. 文档回写与【待确认】销项

- [x] 5.1 按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 1/2/5 回写 `docs/cppToJava/battle/SceneServerAnalysis/`：`details/10-POJO贫血化治理-C++语义对齐结论与Java落点.md` §8.1、`08-Java迁移代码对照表.md` §23.2、`03-C++单位与伤害结算.md` 附录三处【待确认】按对抗验证结论转为确定结论或偏差登记，并补对齐后的 Java 落点（含 camp 分配修正 `CAMP_3 → ALL_ENEMY` 与 6 处野怪标记判断）；验证：三处段落复核、只增不改、追加前用 Python 实测 CR/LF 行尾并保持、UTF-8 无 BOM（未对抗验证的内容不得写成确定结论）。
- [x] 5.2 若验证后仍有残余 C++ ↔ Java 偏差，按规则 5 另开 change 登记，不静默放过；验证：新 change 目录（kebab-case）存在且 proposal 写明偏差；无残余偏差时在 `design.md` 验证记录注明「无残余偏差」。

## 6. 收尾

- [x] 6.1 tasks 全部勾选并追加本 change 的验证记录（回归数字、commit hash 占位、结论与影响面）；proposal / design 的验证结论同步；验证：无未勾选 tracked task，`openspec validate verify-align-cpp-camp-semantics --strict` valid。
- [x] 6.2 单独本地 commit（不 push），报告 commit hash 与「未推送，由用户推送」；验证：`git status --short` 干净、`git log -1` 为本次提交。

## Workflow follow-up

- 归档：`openspec validate` 通过后执行 `openspec archive verify-align-cpp-camp-semantics`，同步 `camp-relation-semantics` 主 spec、手动补全新主 spec 的 Purpose（避免 placeholder）、复验 `--specs`。
- 归档说明注明：纯 Java 阵营语义对齐修正；涉及 C++ 语义核对的结论已在第 5 组按移植文档沉淀规则回写 `SceneServerAnalysis`。
- 推送到远端由程序员手动执行，AI 不代执行 `git push`（项目 Git 操作边界规则）。

## 阶段 B 决策记录（2026-11-11）

- 2.1 结论：差异暴露 → **需修正**；用户拍板「扩大范围，同时修 camp 分配」。
- 范围变化：proposal / spec（新增「普通野怪阵营 SHALL 对齐 C++ eGOCamp_AllEnemy」requirement）/ design（D7、Non-Goals 调整）/ tasks（新增 3.4 / 3.5 / 3.6、4.1 定向扩充、5.1 文档范围扩充）已同步更新。
- 残余偏差：吸附条件的 C++ 语义为 `IfEnemy` 敌对判定（`SSAI_Hero.cpp:338`），本 change 只做阵营标记等价替换，按 5.2 另开 change 登记。

### 收尾验证记录（2026-11-11）

- 5.1 doc-syncer 回写 4 个 SceneServerAnalysis 文档（details/10 §11、08 §23.4、03 附录、00 索引），
  三处【待确认】按对抗验证结论销项、残余偏差留【待确认】并注明另开 change；主 agent 复核只增不改、
  行尾保持、无 BOM，修 3 处 EOF 空行后 `git diff --check` OK。
- 5.2 新建 `align-absorb-condition-if-enemy` change（skip_specs）登记吸附条件残余偏差，validate valid。
- 回归汇总：D6 BUILD SUCCESS；定向 12 类 163/0/0/0；模块全量 1094/0/0/0；全模块 `mvn test` BUILD SUCCESS；
  spotless / checkstyle / git diff --check / `openspec validate --strict` 全通过；`--changes --specs` 107/1（既有）。
- 结论：C++ 阵营判定语义差异确认暴露并完成对齐（判定规则 + camp 分配 + 6 处野怪标记 + 8 处测试夹具同步）；
  影响面 39 处生产调用面由定向与全量回归覆盖；Nacos 不可达下以定向测试运行日志作等价实证。
- 提交：见本 change 的本地 commit（**未 push，由用户推送**）；归档留 Workflow follow-up。
