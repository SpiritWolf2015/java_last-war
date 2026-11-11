# Tasks

> 所有 `mvn` 命令前必须先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（JDK 21）。
> 本 change 只改 `AttributeModifier.java` 与 `HeroAttributeTest.java`，不改其它生产 Java 代码。

## 1. 实测与定稿（已完成）

- [x] 1.1 全库实测 3 个构造器的时间源、15 个 `new AttributeModifier` 调用点归类、同名内部类、startTime/endTime
  读取方、门禁构造器检查；验证：pojo 类生产零构造、测试 11 处、duration 全为 -1、断言不依赖 startTime 绝对值，
  结论见 design.md § Context。
- [x] 1.2 用 AskUserQuestion 让用户定修复口径；验证：用户选「构造器传 nowMillis」。

## 2. 建 change 与 artifacts

- [x] 2.1 `openspec new change fix-attribute-modifier-time-source` 并写 proposal / design / tasks / delta spec；
  验证：`openspec validate fix-attribute-modifier-time-source --strict` valid，4 个 artifacts 纯 LF。

## 3. 构造器时间源修复

- [x] 3.1 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/attribute/AttributeModifier.java`：3 个构造器
  末尾增加 `long nowMillis` 参数，`this.startTime = System.currentTimeMillis()` → `this.startTime = nowMillis;`，
  3 处 Javadoc 补 `@param nowMillis`（规则 29）；验证：`grep -c "System.currentTimeMillis" 文件` 为 0，
  `grep -c "long nowMillis" 文件` 为 3。
- [x] 3.2 `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/attribute/HeroAttributeTest.java`：11 处
  `new AttributeModifier(...)` 末尾传 `0L`；验证：全库 `grep -rn "new AttributeModifier("` 复核 pojo 类 11 处全部带
  `0L`，3 个同名内部类调用点保持不动；`mvn -pl scene-server -Dtest=HeroAttributeTest test` 全绿。
- [x] 3.3 全库残留复核：`grep -rn "System.currentTimeMillis" AttributeModifier.java` 零命中；
  `grep -rn "new AttributeModifier(" scene-server/src` 的 14 处中 pojo 类 11 处全部参数化，3 处同名内部类不动；
  验证：D6 `mvn -pl scene-server -am clean test-compile` BUILD SUCCESS。

## 4. spec 同步与回归

- [x] 4.1 delta spec 的 ADDED requirement 覆盖 3 个 scenario，`battle-pojo-anemia` 主 spec 归档时同步；验证：
  `openspec validate fix-attribute-modifier-time-source --strict` valid，requirement 首行含 SHALL、正文单行。
- [x] 4.2 三级回归：D6（3.3 已跑）、定向 `BattleLayerContractTest,HeroAttributeTest,BuffRuleTest`、模块全量
  `mvn -pl scene-server test`、全模块 `mvn test`；验证：全部 BUILD SUCCESS、模块全量测试数无回归。
- [x] 4.3 静态校验：`mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` /
  `openspec validate --changes --specs`；验证：全通过（既有历史 change 的 1 个 failed 如实登记），
  2 个改动 Java 文件纯 CRLF、change artifacts 纯 LF、无临时脚本残留。

## 5. 收尾

- [x] 5.1 tasks 全部勾选并追加验证记录（回归数字、残留复核结论、影响面）；验证：无未勾选 tracked task、
  `openspec validate --strict` valid。
- [x] 5.2 单独本地 commit（不 push），报告 commit hash 与「未推送，由用户推送」；验证：`git status --short` 干净、
  `git log -1` 为本次提交。

## Workflow follow-up

- 归档：`openspec validate` 通过后由用户触发，同步 `battle-pojo-anemia` 主 spec 并归档 change。
- 归档说明注明：纯 Java 构造器时间源收敛、生产行为零变化、无 C++ 语义变更，不适用 SceneServerAnalysis 回写。
- 推送到远端由程序员手动执行，AI 不代执行 `git push`。

### 收尾验证记录（2026-11-11）

- 3.1/3.2/3.3 实施：`AttributeModifier` 3 个构造器末尾加 `long nowMillis`，`startTime = nowMillis`
  替换 `System.currentTimeMillis()`，3 处 Javadoc 补 `@param nowMillis`（规则 29）；`HeroAttributeTest`
  11 处构造调用传固定 `0L`。生产 Java 仅改这 1 个 pojo 文件；`EffectConfig` / `BuffEffect` /
  `AttributeCalculator` 三个同名内部类调用点保持不动。
- 残留复核：`AttributeModifier.java` 的 `System.currentTimeMillis` 归零；全库 14 处 `new AttributeModifier(`
  中 pojo 类 11 处全部带 `0L`，3 处同名内部类不动；D6 `mvn -pl scene-server -am clean test-compile` BUILD SUCCESS。
- 4.1/4.2/4.3 回归：门禁 / HeroAttributeTest / BuffRuleTest 定向全绿；模块全量 **1093 / 0 / 0 / 0**
  （与收敛后基线持平）；全模块 `mvn test` BUILD SUCCESS；`spotless:check` / `checkstyle:check` /
  `git diff --check` / `openspec validate fix-attribute-modifier-time-source --strict` 全通过；
  `openspec validate --changes --specs` **110 passed / 1 failed**（既有历史 change `fix-hero-auto-attack-and-relive`
  的 Purpose placeholder，与本 change 无关，不因此放宽）。
- 行尾：2 个改动 Java 文件纯 CRLF；4 个 change artifacts 纯 LF；无临时脚本残留。
- 结论：pojo 构造器不再触达系统时间源，时间由调用方传入；生产零构造调用点、测试 duration 全为 -1
  （endTime=MAX），行为不变。门禁构造器上层类型检查对 `long` 基础参数仍通过。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
