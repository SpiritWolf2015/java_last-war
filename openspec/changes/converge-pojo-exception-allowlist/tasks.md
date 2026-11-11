# Tasks

> 所有 `mvn` 命令前必须先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（JDK 21）。
> 本 change 只改 `BattleLayerContractTest.java` 与 openspec 文档，不改任何生产 Java 代码。

## 1. 实测与定稿（已完成）

- [x] 1.1 全库逐方法实测 35 项例外登记：声明、方法体特征、生产/测试调用点、`hasBusinessFeature` 模拟判定；验证：34 项冗余 / 1 项真需要 / 0 死代码，结论见 design.md § Context。
- [x] 1.2 用 AskUserQuestion 让用户定本轮拆法；验证：用户选「一次收敛到最小集合」。

## 2. 门禁清单收敛

- [x] 2.1 `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/layer/BattleLayerContractTest.java`：把 `D1_ALLOWED_METHODS` 收敛为 `Map.of(GameUnit.class, Set.of("normalizePermille"))`，删除 Hero / BattleInfo 条目与 GameUnit 其余 12 项；同步 Javadoc 为「仅保留被门禁命中的最小集合」（规则 29）；验证：`grep -n "D1_ALLOWED_METHODS" -A4` 只剩 1 项且 `d1AllowedMethodsAreDeclaredAndNonRedundant` 定向通过。
- [x] 2.2 同文件删除 `VALUE_OBJECT_PRIMITIVES` 常量与 Javadoc、`valueObjectPrimitivesAreDeclaredAndNonRedundant` 测试、`isRegisteredException` 中对该清单的分支；清理随之未使用的 import（如 `Vector3` / `InventoryItem` / `AttributeModifier` / `AttributeValue` / `PassiveSkillConfig` / `PassiveEffectConfig`）；验证：`grep -n "VALUE_OBJECT_PRIMITIVES\|valueObjectPrimitives" 文件` 零命中，`mvn -pl scene-server -Dtest=BattleLayerContractTest test` 全绿且核心断言全保留。
- [x] 2.3 门禁负向验证：临时给 `Vector3.add` 方法体加 `System.currentTimeMillis();` → 定向 SHALL 失败并精确报出 `[Vector3.add]`，恢复后基线绿；验证：负向 exit=1 且报出方法名、恢复后 exit=0，实证门禁敏感度提升（**未放宽任何断言**）。

## 3. spec 同步

- [x] 3.1 归档前核对 `battle-pojo-anemia` req1「登记名单 SHALL 为经逐方法论证的最小集合」表述与收敛结果吻合（不改）；验证：读 spec 确认无矛盾。
- [x] 3.2 delta spec `specs/battle-pojo-primitive-exceptions/spec.md` 的 ADDED requirement 覆盖 3 个 scenario，主 spec 归档时同步；验证：`openspec validate converge-pojo-exception-allowlist --strict` valid，requirement 首行含 SHALL、正文单行。

## 4. 回归与静态校验

- [x] 4.1 三级回归：D6 `mvn -pl scene-server -am clean test-compile`、定向 `BattleLayerContractTest` + 相关 pojo 测试、模块全量 `mvn -pl scene-server test`、全模块 `mvn test`；验证：全部 BUILD SUCCESS、模块全量测试数无回归。
- [x] 4.2 静态校验：`mvn spotless:check`、`mvn checkstyle:check`、`git diff --check`、`openspec validate converge-pojo-exception-allowlist --strict` 与 `openspec validate --changes --specs`；验证：全通过（既有历史 change 的 1 个 failed 如实登记），门禁文件纯 CRLF、change artifacts 纯 LF。

## 5. 收尾

- [x] 5.1 tasks 全部勾选并追加验证记录（回归数字、负向验证结论、影响面）；验证：无未勾选 tracked task、`openspec validate --strict` valid。
- [x] 5.2 单独本地 commit（不 push），报告 commit hash 与「未推送，由用户推送」；验证：`git status --short` 干净、`git log -1` 为本次提交。

## Workflow follow-up

- 归档：`openspec validate` 通过后由用户触发，同步 `battle-pojo-primitive-exceptions` 主 spec 并归档 change。
- 归档说明注明：纯门禁清单收敛、生产代码零改动、无 C++ 语义变更，不适用 SceneServerAnalysis 回写。
- 推送到远端由程序员手动执行，AI 不代执行 `git push`。

### 收尾验证记录（2026-11-11）

- 2.1/2.2 门禁清单 35 → 1 项（D1 仅 `GameUnit.normalizePermille`），删除 VALUE 清单与自洽性测试、8 个未使用 import；门禁 @Test 15 → 14，核心断言全保留、零放宽。生产 Java 代码零改动。
- 2.3 负向验证：临时给 `Vector3.add` 加 `System.currentTimeMillis();` → 定向失败并精确报出 `[Vector3.add]`，恢复后基线绿，实证门禁敏感度提升。
- 3.1/3.2 `battle-pojo-anemia` req1「最小集合」表述吻合不改；delta spec ADDED requirement `openspec validate --strict` valid。
- 4.1 回归：D6 BUILD SUCCESS；定向（门禁 + GameUnitTest/NPCTest/Vector3/Position 等）全绿；模块全量 **1093 / 0 / 0 / 0**（1094 − 1 个删除的自洽性测试）；全模块 `mvn test` BUILD SUCCESS。
- 4.2 静态：`spotless:check` / `checkstyle:check` / `git diff --check` 全通过；`openspec validate converge-pojo-exception-allowlist --strict` valid；`--changes --specs` **109 passed / 1 failed**（既有历史 change `fix-hero-auto-attack-and-relive` 的 Purpose placeholder，与本 change 无关，不因此放宽）。
- 改动文件：门禁 Java 文件纯 CRLF；4 个 change artifacts 纯 LF；无临时脚本残留。
- 结论：34 项冗余登记已收敛，门禁对这 34 个方法由「跳过」改为「按方法体特征扫描」；真需要登记的 1 项保留。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
