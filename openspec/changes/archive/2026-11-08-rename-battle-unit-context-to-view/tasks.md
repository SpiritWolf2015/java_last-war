## 1. 建立 artifacts

- [x] 1.1 `openspec/changes/rename-battle-unit-context-to-view/` 下建 `proposal.md`、`design.md`、
      `tasks.md`、`specs/battle-context-naming-consistency/spec.md`（delta 用 `## ADDED Requirements`，
      零语义变更不建 MODIFIED，依据 `fix-battle-spec-purpose-sections` D1）
- [x] 1.2 proposal 写明 Why / What / Capabilities / Impact（含 A1-A9 与不适用 SceneServerAnalysis 回写）
- [x] 1.3 design 写明 D1-D6、逐文件清单、双向依赖 / 反射 / 行尾实测、Architecture Principles Compliance 16 项

## 2. 前置实测（已完成，作为实施依据）

- [x] 2.1 全库 `files_with_matches` 取齐活代码清单：`scene-server/src` 16 个文件（15 main + 1 test），
      活主 spec 2 个；归档 change 文档 10+ 个登记为历史快照不改
- [x] 2.2 反射 / 字符串核查：无 `Class.forName("...BattleUnitContext")`、无按类名字符串比较；
      测试 3 处 `.class` 为编译期强引用；`BattleLayerContractTest` 不含该类型
- [x] 2.3 行尾实测：Java 文件纯 CRLF、2 个主 spec 纯 LF、新建 change 文档纯 LF；
      Edit 精确替换各自保持，不整文件转换
- [x] 2.4 目标名定为 `BattleContextView`（两处 design 已登记的更后续候选），语义零变更

## 3. 代码侧改名

- [x] 3.1 `git mv`：`main/.../battle/world/BattleUnitContext.java` → `BattleContextView.java`；
      `test/.../battle/world/BattleUnitContextContractTest.java` → `BattleContextViewContractTest.java`
- [x] 3.2 接口本体：类型名、类级 Javadoc 中的旧名同步为 `BattleContextView`（`extends` 列表零改动）
- [x] 3.3 生产 main 类型引用（import / 字段 / 参数 / 返回 / 局部变量 / implements）逐文件 `replace_all`：
      `battle/manager/BattleSession.java`、`gameobject/unit/GameUnit.java`、`gameobject/unit/Hero.java`、
      `gameobject/unit/NPC.java`、`gameobject/factory/BattleUnitFactory.java`、`skill/SkillEffect.java`、
      `sight/api/SightContext.java`、`battle/move/BattleUnitMovementService.java`、
      `battle/combat/BattleUnitCombatService.java`、`ai/robot/RobotBtUtil.java`、
      `battle/system/SightSystem.java`
- [x] 3.4 纯注释文本同步：`battle/world/UnitRegistry.java`、`battle/world/BattleMovementAccess.java`、
      `battle/world/BattleCombatAccess.java`（以及 3.3 各文件内的 Javadoc / 行注释）
- [x] 3.5 契约测试类：类名、`@DisplayName("...")`、3 处 `BattleUnitContext.class`、
      2 处 `BattleUnitContextContractTest::signature` 全部同步；断言数与用例名零改动
- [x] 3.6 逐文件 grep 复核：`scene-server/src` 下 `BattleUnitContext` 命中数归零；
      `git diff` 逐文件确认只换类型名、无逻辑 / 行尾 / import 分组变化

## 4. 活主 spec 同步

- [x] 4.1 `openspec/specs/battle-object-graph-composition/spec.md`：4 处旧名替换为 `BattleContextView`
      （2 条 requirement 正文 + 2 条 scenario），requirement / scenario 语义零改动，保持纯 LF
- [x] 4.2 `openspec/specs/battle-context-residual-closure/spec.md`：Purpose 1 处旧名替换，
      requirement 正文零改动，保持纯 LF
- [x] 4.3 复核 2 个主 spec 除类型名外无其它改动

## 5. 回归（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`）

- [x] 5.1 定向：`mvn -pl scene-server "-Dtest=BattleContextViewContractTest,BattleLayerContractTest" test`
- [x] 5.2 模块全量：`mvn -pl scene-server test`
- [x] 5.3 全模块：`mvn test`

## 6. 静态校验

- [x] 6.1 `mvn spotless:check` 通过（零行尾 / import 分组问题）
- [x] 6.2 `mvn checkstyle:check` 零新增 WARN
- [x] 6.3 `git diff --check` 无输出
- [x] 6.4 `openspec validate --changes` 与 `openspec validate --specs` 全通过

## 7. 归档与提交

- [x] 7.1 同步新增 capability 主 spec `openspec/specs/battle-context-naming-consistency/spec.md`，
      `openspec archive rename-battle-unit-context-to-view -y`
- [x] 7.2 归档说明注明：纯 Java 命名重构、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`
      第 4 节**不适用** `SceneServerAnalysis` 回写
- [x] 7.3 `git add` + 本地 `git commit`（不 push），报告 commit hash 与「未 push，由你推送」

## 验证记录

- 前置实测（2.x）：`scene-server/src` 16 文件（15 main + 1 test）、活主 spec 2 个；反射 / 字符串零风险；
  Java 纯 CRLF、主 spec 与新建 change 文档纯 LF。
- 实施（3.x / 4.x）：`git mv` 2 个文件；18 个文件 `replace_all` 精确替换；`scene-server/src` 与
  `openspec/specs` 旧名 grep 归零；`git diff --stat` 18 文件 / 74 增 / 74 删（纯对称替换，行尾保持）。
- 首次定向测试被 `spotless:check` 拦下：`BattleC...` < `BattleU...` 导致 import 排序位置前移
  （design D5 初判「ASCII 排序位置不变」有误，已按实测修正）；`mvn spotless:apply` 增量归位后
  diff 仍 74 / 74、行尾保持纯 CRLF。
- 回归（5.x，先 export JDK 21）：定向 `BattleContextViewContractTest,BattleLayerContractTest`
  **18 / 0 / 0**；模块全量 `mvn -pl scene-server test` **1087 / 0 / 0**；全模块 `mvn test`
  **BUILD SUCCESS**（9 模块全绿）。
- 静态校验（6.x）：`mvn spotless:check` BUILD SUCCESS；`mvn checkstyle:check` BUILD SUCCESS
  （零新增 WARN）；`git diff --check` 无输出；`openspec validate --changes` **13 / 0**、
  `--specs` **83 / 0**。
- 归档与提交（7.x）：见本 change 的本地 commit（未 push，由用户推送）。
