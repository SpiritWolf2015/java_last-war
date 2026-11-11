# Tasks

> 所有 `mvn` 命令前必须先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（JDK 21）。
> 口径经用户拍板更新为「验证 + 修正一次做完」；修正口径经二次拍板为「保留野怪标记 + 追加 isEnemy」（口径 A，见 design.md D2）。

## 1. 偏差复核（只读）

- [x] 1.1 只读核对 C++ `SSAI_Hero.cpp:318-393` 吸附条件的完整判定链（`IfWildNPC` / `bIfCanControl` / `IfEnemy` / `eOT` 匹配），与 Java 5 处野怪标记判断逐项对照，产出证据清单；验证：清单覆盖全部 grep 命中、不切片（用 `grep -E`），结论见 design.md § Context / D6。
- [x] 1.2 判定「阵营标记近似 + 追加敌对校验」是否与 C++ 两层语义一致、现有配置下是否行为不变，登记差异组合；验证：结论逐项有 C++ 与 Java 源码行号支撑（design.md § Context / D2 / D3）。

## 2. 修正（口径 A）

- [x] 2.1 5 处吸附 / 野怪条件在既有野怪标记之后**追加** `CampRelationService.isEnemy(target, hero)`（`RobotAbsorbAction` / `RobotAbsorbingCondition` / `RobotHasCpForAbsorbCondition` / `RobotMonsterTypeCondition` / `BattleSpecialActionAppService`），两层注释分别引用 `SSAI_Hero.cpp:327` / `:338`；`BattleUnitEventBridgeService.shouldCountLastHit` 保持不动；验证：全库 `grep -rnE "GameObjectCamp.ALL_ENEMY|CampRelationService.isEnemy"` 复核 5 处两层齐备、1 处排除；定向 `mvn -pl scene-server "-Dtest=RobotHighFreqNodesSemanticTest,GoodsAbsorbTest,RobotBuyItemAbsorbPrepareSkillTest,BattleUnitEventBridgeServiceTest,AbsorbTargetEnemyCheckTest,CampRelationServiceTest" test` 86 / 0 / 0 / 0 全绿。
- [x] 2.2 补对抗测试覆盖「野怪 ALL_ENEMY × 各英雄 camp 恒放行」「非野怪的敌对 NPC（CAMP_2/4/6）仍被拒」「同奇偶 / ALL_PEACE / 两侧 ALL_ENEMY 不敌对」；验证：`AbsorbTargetEnemyCheckTest`（7 例）+ `RobotHighFreqNodesSemanticTest` / `CampRelationServiceTest` 新增用例，覆盖全部差异组合，定向与模块全量测试全绿。
- [x] 2.3 三级回归与静态校验；验证：D6 / 模块全量 1102 / 全模块 `mvn test` / spotless / checkstyle / `git diff --check` / `openspec validate --strict` 全通过（详见「验证记录」）。
- [x] 2.4 按移植文档沉淀规则派 `doc-syncer` 回写 SceneServerAnalysis 三处【待确认/残余偏差】，主 agent 复核（只增不改、行尾保持）；验证：4 份文档共 100 insertions / 0 删除，行尾（03 / 00 纯 CRLF，08 / 10 纯 LF）与 BOM 复核通过，`git diff --check` 全树 EXIT=0；联调【待确认】原文保留、只销第 1 条。
- [x] 2.5 追加验证记录、tasks 全勾选、`openspec validate --strict` valid；验证：无未勾选 tracked task。
- [x] 2.6 单独本地 commit（不 push），报告 commit hash 与「未推送，由用户推送」。

## 验证记录

- D6 编译：首次 `mvn -pl scene-server -am clean test-compile` 因 `clean` 后 `common/target/classes` 内部类 `.class` 未重生成（`NoSuchFileException`）失败；改为先 `mvn -pl common clean install -DskipTests`、再 `mvn -pl scene-server -am test-compile` 通过（`D6_EXIT=0`）。属构建产物时序，非代码缺陷。
- 定向 6 类：86 / 0 / 0 / 0（含 `AbsorbTargetEnemyCheckTest` 7 例）；首次在 JUnit 发现阶段因编译产物中间状态报 `NoClassDefFoundError: BattleContextView`，产物齐全后重跑即全绿。
- 模块全量 `mvn -pl scene-server test`：1102 / 0 / 0 / 0，`BUILD SUCCESS`。
- 全模块 `mvn test`：`BUILD SUCCESS`（各模块汇总均 0 failures / 0 errors）。
- `mvn spotless:check` 通过（`SPOTLESS_EXIT=0`）；`mvn checkstyle:check` `CHECKSTYLE_EXIT=0`（warning 级别不阻断）。改动文件 `JavadocStyle` warning 为中文句号与 Checkstyle 英文句点要求的全项目固有冲突（存量同样命中），不改中文句号以遵守中文注释规则；新增测试文件 `JavadocVariable` 已补 Javadoc 消除，补后定向 7 / 0 / 0 / 0 与 spotless 复验通过。
- `openspec validate align-absorb-condition-if-enemy --strict`：valid；`openspec validate --changes --specs`：109 passed / 1 failed，唯一 failed 为历史 change `fix-hero-auto-attack-and-relive` 的 overview Purpose placeholder（既有，不改他人 change）。
- `git diff --check` 全树：EXIT=0，无空白错误；仅有 `core.autocrlf` 的 CRLF 提示（非错误，artifacts 工作区保持与 HEAD 一致的 LF）。
- 文档回写复核：4 份文档 100 insertions / 0 删除（纯追加），`details/10` / `08` 保持纯 LF、`03` / `details/00` 保持纯 CRLF，无 BOM、末尾单换行；新增段落口径与口径 A 一致，未出现「已用 isEnemy 替换野怪标记」类误写。
- 端到端 `robot-client` 联调受 Nacos `127.0.0.1:8848` 不可达限制，按规则 5 保留【待确认】，以定向 surefire 运行日志作等价实证。

## Workflow follow-up

- 本 change 完成修正后保持活动，归档由用户单独触发；归档时同步 `absorb-monster-target-check` 主 spec。
- 推送到远端由程序员手动执行，AI 不代执行 `git push`。
