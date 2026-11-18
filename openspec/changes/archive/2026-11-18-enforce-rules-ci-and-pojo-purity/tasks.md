## 0. 建 change 产物

- [x] 0.1 本 change 的 `proposal.md` / `design.md` / `tasks.md` 与 3 个 spec delta
      （`battle-pojo-anemia`、`comment-and-log-language`、`battle-thread-safety`）。
- [x] 0.2 `openspec validate --changes` 通过，勾选时记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0（含本 change）。

## 1. 批次 1：`UserNetInfo.isValid` 迁移服务层并销项

- [x] 1.1 新建 `scene-server/src/main/java/.../sceneserver/battle/service/UserNetInfoService.java`：
      `implements InBattleService`，`public static boolean isValid(UserNetInfo info)`，
      含 `info == null` 兜底 + `getGateServerId()>0 && getGameClientNetId()>0`；
      类/方法中文 Javadoc。
- [x] 1.2 `scene-server/.../battle/manager/UserNetInfo.java`：加 `@Getter`/`@ToString`，
      删除 2 个手写 getter、`toString()`、`isValid()`；保留字段与构造器；
      源码零手写方法（对应 Scenario 3.1）。
- [x] 1.3 改 5 处调用点为 `!UserNetInfoService.isValid(netInfo)`：
      `scene-server/.../battle/service/BattleService.java:661`、`:1279`、
      `scene-server/.../battle/processor/BattleMessageOutbound.java:43`、
      `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:277`、`:330`；
      不改方法签名、不动 DI 装配图（manager/processor 两包各补一行 service import，
      battle.service 同包可见）。首轮 grep 被 head_limit 截断漏了 `EnhancedBattleSessionManager:277,330`，
      test-compile 报错后全库重查补齐，共 5 处；全库 `netInfo.isValid()` 零残留。
- [x] 1.4 `BattleLayerContractTest.java`：从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 删除
      `UserNetInfo` 的 FQN（36→35），新增 `userNetInfoShallBeCleanAndUnregistered`
      语义锁定测试（断言零手写方法、未登记、无 `isValid` 方法）（对应 Scenario 3.1/3.2）。
- [x] 1.5 批次 1 定向回归：
      `mvn -pl scene-server -Dtest=BattleLayerContractTest test`（应为 18 例），
      另跑 `mvn -pl scene-server -Dtest=UserNetRegistryTest,BattleServiceFinishBattleReportTest,BattleServiceHeroAppearNotifyTest,BattleServiceHeroVarietyBootstrapTest,BattleServiceSelectRunePhaseTest test` 确认调用点相关测试。
      勾选时记录：命令、退出码、用例数。
      证据：EXIT=0 / BUILD SUCCESS，42 例全绿（BattleLayerContractTest 20 + 调用点相关 22）。
      另 `mvn spotless:check` EXIT=0、`mvn checkstyle:check` EXIT=0（硬门禁接受 Lombok import 分组）。
- [x] 1.6 真红验证：临时把 `isValid()` 写回 `UserNetInfo.java`（不销项），
      `pojoClassesHoldNoHandwrittenMethods` + 语义锁定测试 SHALL FAIL；
      `try/finally` 自动恢复后复跑全绿（对应 Scenario 3.2）。记录 FAIL 用例名与退出码。
      证据：`BROKEN` EXIT=1，20 例中仅 2 例 FAIL：`pojoClassesHoldNoHandwrittenMethods`
      （精确报 `未登记的 pojo 手写方法: [UserNetInfo.[isValid]]`）与
      `userNetInfoShallBeCleanAndUnregistered`（`UserNetInfo SHALL 零手写方法`）；
      `RESTORED=1` 后 `BASELINE_GREEN=1` EXIT=0。
- [x] 1.7 **单独本地 commit（不 push）**，message 注明本 change 名与「批次 1：isValid 迁移销项」。

## 2. 批次 2：中文注释 / 英文 log 双向扫描器 + 修存量

- [x] 2.1 新建 `scripts/ci/check_language.py`（Python、UTF-8 无 BOM、纯 LF、跨平台）：
      方向 A 扫日志/System.out/异常消息首个字符串字面量的 CJK（Scenario 2.1）；
      方向 B 扫英文说明性注释（≥3 英文词 + 空格、不含 CJK、不命中例外）（Scenario 2.2/2.3）；
      例外集逐条对应规则第 4 节；`--root` 参数、排除 `target/`/`generated-sources/`、
      违规清单 + 退出码 1、全绿 0。
- [x] 2.2 修 6 处中文异常消息为英文（保持语义）：
      `RobotConfigDrivenBehaviorTreeTest.java:112`、`RobotSkillSelectionTest.java:109`、
      `HeroWantUseSkillChaseTest.java:45`、`SolderBornHpAndMoveTest.java:161`、
      `AllInOneImportCoverageTest.java:80`、`:126`。
- [x] 2.3 修 4 处 `// default no-op` 为中文注释（`// 默认空实现`）：
      `NacosAwareConnector.java:249`、`PassiveEffect.java:34`、`SkillEffect.java:432`、`:496`。
- [x] 2.4 `scripts/ci/check_all.py`：把语言扫描器接入为独立步骤（`sys.executable` 调用），
      步骤总数 4→5（批次 3 后为 6）；步骤编号、docstring、覆盖规则说明同步。
- [x] 2.5 全库基线：`python scripts/ci/check_language.py --root .` 违规数 SHALL 为 0
      （Scenario 2.4）；记录 scanned 文件数、违规数、退出码。
      证据：修存量前 `scanned=1050 violations=10`（4 处 `default no-op` + 6 处中文异常消息，
      wire 布局注释已被例外正确排除）；修存量后 `scanned=1050 violations=0`，EXIT=0。
- [x] 2.6 真红验证：植入中文日志（`LOGGER.info("中文测试")`）与英文注释
      （`// This is an English explanatory comment`），扫描器 SHALL 各报 1 处并 FAIL（exit=1）；
      清理后复跑 EXIT=0（对应 Scenario 2.1/2.2）。
      证据：首轮真红暴露真实覆盖缺口——链式 `LoggerFactory.getLogger(...).info(...)` 未被
      `LOG_CALL` 匹配；收紧 `LOG_RECEIVER` 覆盖 `LOGGER/log/...`、`getLogger(...)`、
      `handler.getLogger()` 三形态后重跑：`BROKEN` EXIT=1，2 处各报 1 条
      （中文日志探针 + 英文说明性注释），`BOTH_DIRECTIONS_DETECTED=1`；
      `RESTORED=1` 后 `BASELINE_GREEN=1` EXIT=0。
- [x] 2.7 批次 2 回归：`python scripts/ci/check_all.py` 端到端 EXIT=0；
      改动过的 6 个测试类定向 `mvn -Dtest=... test` 通过（确认中文改英文未破坏断言）。
      勾选时记录命令、退出码、用例数。
      证据：`python scripts/ci/check_all.py`（5 步）端到端 EXIT=0 / ALL CHECKS PASSED，
      `language: scanned=1050 violations=0、`encoding: scanned=2307 violations=0`，JDK 21.0.12；
      改动的 5 个测试类定向 `mvn -pl scene-server,all-in-one -Dtest=... test` EXIT=0。
      首轮 checkstyle 曾因翻译行 126 字符 FAIL，缩短 `HeroWantUseSkillChaseTest` 消息后复绿；
      `RobotSkillSelectionTest:109` 的 150 字符长字符串按 checkstyle ignorePattern 合规豁免。
- [x] 2.8 **单独本地 commit（不 push）**，message 注明「批次 2：语言规则双向 CI 门禁」。

## 3. 批次 3：战斗内零锁成文规则 + CI 脚本

- [x] 3.1 新建 `.codebuddy/rules/战斗内线程安全与零额外加锁规则.md`：
      C++ N+1 依据（`01-C++消息与线程模型.md §6`、`BATTLE_THREAD_OWNERSHIP_AUDIT.md §10`，
      绝对路径引用）、违规 API 清单、战斗逻辑层包范围、§10.3 保留清单白名单逐文件理由、
      「新增违规走 command 通道不得扩白名单」「stale 销项」纪律、与 A1/A6 的关系。
- [x] 3.2 新建 `scripts/ci/check_battle_no_lock.py`（Python、跨平台）：
      扫描 `battle/` 业务子包 + `gameobject/` 等运行态包，命中违规 API 且文件不在白名单 → 违规；
      白名单中已无违规 API 的文件 → stale 违规；`--root`、排除目录、
      违规清单 + 退出码 1、全绿 0（对应 Scenario 3.1/3.2/3.3）。
- [x] 3.3 `scripts/ci/check_all.py`：把零锁扫描器接入为独立步骤，步骤总数 5→6；
      docstring、步骤编号同步。
- [x] 3.4 全库基线：`python scripts/ci/check_battle_no_lock.py --root .` 违规数 SHALL 为 0
      （22 个现存文件全在白名单，Scenario 3.4）；记录命中文件数、违规数、退出码。
      证据：`scanned=396 allowlist=22 used=22 violations=0`，EXIT=0；
      22 个白名单文件全部确实仍含违规 API（无 stale）。
- [x] 3.5 真红验证：在范围外业务类临时注入 `private volatile int probe;`，
      扫描器 SHALL 报该文件并 FAIL（exit=1）；再临时删掉一个白名单文件里的违规 API，
      stale 校验 SHALL FAIL；`try/finally` 自动恢复后复跑 EXIT=0
      （对应 Scenario 3.1/3.3）。
      证据：组 A 注入 `__LockProbe.java`（volatile + synchronized）→ EXIT=1，
      精确报 `battle/model/__LockProbe.java:3 未登记的并发保护 API volatile（共 2 处）`，
      `GROUP_A_BLOCKED=1`；组 B 注释掉 `BattleActorRuntime` 的 AtomicBoolean → EXIT=1，
      精确报 `STALE battle/manager/BattleActorRuntime.java ... SHALL 从白名单销项`，
      `GROUP_B_STALE_DETECTED=1`；`PROBE_REMOVED` + `RESTORED=1` 后 `BASELINE_GREEN=1` EXIT=0。
- [x] 3.6 批次 3 回归：`python scripts/ci/check_all.py`（6 步）端到端 EXIT=0；
      记录每步通过情况。
      证据：`python scripts/ci/check_all.py`（6 步）端到端 EXIT=0 / ALL CHECKS PASSED，
      `encoding 2309 / language 1050 / battle-no-lock 396` 三扫描均 0 违规，JDK 21.0.12；
      `py_compile` 三脚本通过；`git diff --check` 通过。
- [x] 3.7 **单独本地 commit（不 push）**，message 注明「批次 3：零锁规则成文 + CI 门禁」。

## 4. 全量验证、文档同步与归档

- [x] 4.1 全量 `mvn test`（BUILD SUCCESS、记录各模块用例数）+ `mvn clean install -DskipTests`；
      `python scripts/ci/check_all.py`（6 步）端到端 EXIT=0；`git diff --check` 通过；
      全库编码 0 违规；既有文件行尾保持不变。
      证据：全量 `mvn test` EXIT=0 / BUILD SUCCESS（common 93 / scene-server 1128 /
      gate 18 / login 14 / central 172 / balance 14 / robot 18，0 Failures）；
      `mvn clean install -DskipTests` EXIT=0 / BUILD SUCCESS；
      `python scripts/ci/check_all.py`（6 步）端到端 EXIT=0 / ALL CHECKS PASSED；
      `git diff --check` 通过；编码 2309 文件 0 违规；既有文件行尾保持
      （01 纯 CRLF、08/00 索引/ci.yml/CODEBUDDY 纯 LF）。
- [x] 4.2 按 `移植文档沉淀规则.md` 派 doc-syncer（token `ss`）：把「§10 零锁结论已硬化为
      CI 门禁」交叉引用追加到 `SceneServerAnalysis`（只增不改、行尾实测）；
      同步 `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md`「仍待后续 change」
      （语言扫描器、零锁规则标为已落地）、`.github/workflows/ci.yml` 注释、
      `CODEBUDDY.md` 规则清单引用。主 agent 复核后提交。
      证据：doc-syncer（token ss）在 `01-C++消息与线程模型.md` 追加 §9（+23 行 CRLF）、
      `08-Java迁移代码对照表.md` 追加 §28（+32 行 LF），纯追加 0 删除、无 BOM、行尾保持；
      主 agent 复核并补「26 逻辑对象 vs 22 实测文件」口径澄清（+6 行 CRLF）；
      未碰混合行尾的 00-索引与术语对照.md 与 details/。另同步 ci.yml 注释、
      00 服务器总索引「仍待后续 change」、CODEBUDDY.md 脚本选型段为 6 步覆盖。
- [x] 4.3 勾选本文件全部条目并补齐各验证任务证据（命令 / 退出码 / 用例数 / commit hash）；
      `openspec validate --changes` 通过并记录。
- [x] 4.4 归档 change（`mv` 到 `openspec/changes/archive/<日期>-enforce-rules-ci-and-pojo-purity/`）
      并按各 spec delta 同步主 spec（2 个新 capability + `battle-pojo-anemia` 追加 requirement）；
      最终本地 commit（不 push），报告三批汇总与 commit hash。
      证据：change 移入 `openspec/changes/archive/2026-11-18-enforce-rules-ci-and-pojo-purity/`；
      主 spec 同步 3 个 delta：`battle-pojo-anemia` 追加「业务判定方法迁 service 并销项」
      requirement、新建 `comment-and-log-language`（4 Scenario）与 `battle-thread-safety`
      （4 Scenario）两个主 spec，均在 Purpose 交叉引用既有的规则层/归属层 capability；
      归档前 validate 12 passed / 0 failed，归档后 11 passed / 0 failed。
