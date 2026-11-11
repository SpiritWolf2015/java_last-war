# Tasks

> 本 change 为「残余偏差登记」，不实施 Java 改动；以下为后续修正 change 的候选任务，供 apply 时拆批。
> 所有 `mvn` 前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 偏差复核（只读）

- [ ] 1.1 只读核对 C++ `SSAI_Hero.cpp:318-388` 吸附条件的完整判定链（`bIfCanControl` / `IfEnemy` / `eOT` 匹配），与 Java 5 处野怪标记判断逐项对照，产出证据清单；验证：清单覆盖全部 grep 命中、不切片（用 `grep -E`）。
- [ ] 1.2 判定「阵营标记近似」是否在现有战斗配置下与 `IfEnemy` 等价，登记差异组合；验证：结论逐项有 C++ 与 Java 源码行号支撑。

## 2. 修正（由后续 change 实施）

- [ ] 2.1 把 5 处吸附 / 野怪判断改为按 `CampRelationService.isEnemy(target, hero)` 对齐 C++（需确认各处能取得英雄单位）；验证：定向 `mvn -pl scene-server -Dtest=RobotHighFreqNodesSemanticTest,GoodsAbsorbTest,RobotBuyItemAbsorbPrepareSkillTest test` 全绿。
- [ ] 2.2 补对抗测试覆盖「同奇偶组合」「ALL_ENEMY 野怪」的吸附判定；验证：新增用例覆盖全部差异组合。
- [ ] 2.3 三级回归与静态校验；验证：D6 / 模块全量 / 全模块 `mvn test` / spotless / checkstyle / `git diff --check` / `openspec validate` 全通过。

## Workflow follow-up

- 本 change 完成登记后归档；修正由后续 change 实施，归档说明注明与 `verify-align-cpp-camp-semantics` 的关系。
- 推送到远端由程序员手动执行，AI 不代执行 `git push`。
