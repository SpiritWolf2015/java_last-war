## 1. 建立 artifacts

- [x] 1.1 `openspec/changes/finalize-battle-layer-marker-contract/` 下建 `proposal.md`、`design.md`、
      `tasks.md`、`specs/battle-layer-marker-contract/spec.md`（delta 用 `## ADDED Requirements`，
      零语义变更不建 MODIFIED，依据 `fix-battle-spec-purpose-sections` D1）
- [x] 1.2 proposal 写明 Why / What / Capabilities / Impact（含 ISP、A1-A9 与不适用 SceneServerAnalysis 回写）
- [x] 1.3 design 写明 D1-D5、矛盾清单表、共性方法实测、执行点复核、Architecture Principles Compliance 16 项

## 2. 前置实测（已完成，作为实施依据）

- [x] 2.1 矛盾清单：叙述层 4 接口 Javadoc `:6` + 规则 §4.1 `:48` + 归档文档；
      约束层 2 主 spec + 契约测试 `:519` + 评审表 `:52` + 4 处 ISP 判定
- [x] 2.2 共性方法实测：controller 25 类仅 23 个 `handle`（已在 `BattleMessageHandler`）；
      service 165 / dao 6 / pojo 44 类**零共性方法**
- [x] 2.3 全库唯一 `extends InBattle*` 角色子接口 = `BattleMessageHandler`（自带 `handle(...)`）
- [x] 2.4 三处执行点（config.yaml / change-review.js / architecture-reviewer.md）经 grep 复核无
      「补方法 / 渐进填充」措辞，零改动
- [x] 2.5 行尾实测：4 个 Java 接口与规则文件均纯 CRLF；新建 change 文档纯 LF

## 3. 实施（仅注释 / 文档，零生产代码改动）

- [x] 3.1 修订 `battle/layer/InBattleController.java`、`InBattleService.java`、`InBattleDao.java`、
      `InBattlePojo.java` 的 Javadoc 第 6 行：改为「按 ISP 永久保持空标记、能力方法由角色子接口承载、
      渐进填充候选已定稿关闭」；各接口原有第二句职责说明原样保留
- [x] 3.2 修订 `.codebuddy/rules/BattleSession拆分开发规则.md` §4.1 第 48 行为同一口径
- [x] 3.3 逐文件复核：只改目标行、行尾保持纯 CRLF、无新 import、行宽 ≤120；
      主 spec / 契约测试 / 生产代码 / 归档文档 / 三处执行点零改动

## 4. 回归（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`）

- [x] 4.1 定向：`mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`
- [x] 4.2 模块全量：`mvn -pl scene-server test`
- [x] 4.3 全模块：`mvn test`

## 5. 静态校验

- [x] 5.1 `mvn spotless:check` 通过
- [x] 5.2 `mvn checkstyle:check` 零新增 WARN
- [x] 5.3 `git diff --check` 无输出
- [x] 5.4 `openspec validate --changes` 与 `openspec validate --specs` 全通过

## 6. 归档与提交

- [x] 6.1 同步新增 capability 主 spec `openspec/specs/battle-layer-marker-contract/spec.md`，
      `openspec archive finalize-battle-layer-marker-contract -y`
- [x] 6.2 归档说明注明：纯注释 / 文档修订、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`
      第 4 节**不适用** `SceneServerAnalysis` 回写
- [x] 6.3 `git add` + 本地 `git commit`（不 push），报告 commit hash 与「未 push，由你推送」

## 验证记录

- 前置实测（2.x）：矛盾清单 4 接口 Javadoc + 规则 §4.1 vs 2 主 spec + 契约测试 `:519` + 评审表 `:52` + 4 处 ISP 判定；
  共性方法实测 controller 25 类仅 23 个 `handle`（已在 `BattleMessageHandler`）、service 165 / dao 6 / pojo 44 类零共性；
  唯一 `extends InBattle*` 角色子接口为 `BattleMessageHandler`；三处执行点无「补方法」措辞；目标文件全纯 CRLF。
- 实施（3.x）：5 文件 **20 增 / 5 删**，仅注释 / 文档；4 个接口 Javadoc 与规则 §4.1 统一为
  「按 ISP 永久空标记 + 能力方法由角色子接口承载 + 渐进填充候选已定稿关闭」；
  各接口原有第二句职责说明原样保留；主 spec / 契约测试 / 生产代码 / 归档文档 / 三处执行点零改动；
  行尾复核 4 接口 13/13、规则 116/116，全纯 CRLF。
- 回归（4.x，先 export JDK 21）：定向 `BattleLayerContractTest` **14 / 0 / 0**；
  模块全量 `mvn -pl scene-server test` **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。
- 静态校验（5.x）：`mvn spotless:check` BUILD SUCCESS；`mvn checkstyle:check` BUILD SUCCESS（零新增 WARN）；
  `git diff --check` 无输出；`openspec validate --changes` **13 / 0**、`--specs` **85 / 0**。
- 归档与提交（6.x）：见本 change 的本地 commit（未 push，由用户推送）。
