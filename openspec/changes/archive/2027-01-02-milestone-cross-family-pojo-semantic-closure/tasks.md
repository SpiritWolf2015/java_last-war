# Tasks（里程碑纲要）

本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档；每个子 change 归档后勾选对应项。
各子 change 落点：判据与基线在 `scripts/ci/`，生产代码在 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/`
与 `.../process/dao/`，语义锁在 `common/src/test/java/.../common/` 与
`scene-server/src/test/java/.../sceneserver/`，执行点在 `openspec/config.yaml`、
`.codebuddy/workflows/change-review.js`、四个 agent 检查表、
`.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.3、`openspec/architecture-principles.md`、
`scripts/ci/check_all.py` 第 17 步。

## 1. 实施前实证复核

- [x] 1.1 复核两处漏报与 22 处真实跨族调用：以 `python scripts/ci/check_cross_family_pojo_access.py --report`
  与变量映射 / 方法推导的只读诊断脚本，记录 `BattleService.java` 的命中清单、
  `BattleInfo` 派生方法数 34、缺失的 `getPlayerInfos` / `isInProgressInitialized`，
  写入 S1 的 design.md Context。验证：诊断输出与 `proposal.md` 的实证数字一致（diff 为空）。
- [x] 1.2 复核 `scope_of()`（`scripts/ci/check_thread_ownership_no_lock.py:89-95`）、
  第 3 步 16 条、第 4 步、第 13 步 8 条 calls=10、第 14 步、第 15/16 步 mode=full、
  第 18/19 步计数，裁定 SHALL NOT 靠改契约声明 / 移包绕过。
  验证：`python scripts/ci/check_all.py` 全 19 步 exit=0，记录基线计数快照。
- [x] 1.3 复核 delta spec 的 MODIFIED 两条（S17 / S20）与主 spec 现有文本一字不差地对应，
  S22~S27 与本节第 3 组验收项一一映射。验证：`openspec validate milestone-cross-family-pojo-semantic-closure --strict` exit=0。

## 2. 子 change 清单

- [x] 2.1 S1 `enforce-x3-lexical-precision`：改 `scripts/ci/check_cross_family_pojo_access.py`
  的 `declared_vars()`（按方法 / 作用域）与 `pojo_methods` 推导（泛型字段空白、boolean `isXxx`），
  补三类具名真红；改 `CrossFamilyPojoAccessContractTest` 与源码形态锁；
  临时回添 `scripts/ci/cross_family_pojo_access_allowlist.txt`（只减不增 + `STALE`），
  同步第 17 步接线与六处执行点、规则文档 4.2.3。
  验证：`python scripts/ci/check_cross_family_pojo_access.py --self-test`、`--report` 全量真红清单、
  全 `check_all.py` 第 17 步；真红验收按 3.2 逐字回退验证。
  **语义锁真红验证**：临时把脚本的 `FIELD_RE` 匹配改回全文件覆盖、把 Lombok 字段正则改回不含空格，
  `X3_VAR_SHADOW_TRUE_RED` / `X3_GENERIC_FIELD_GETTER_TRUE_RED` /
  `X3_BOOLEAN_IS_GETTER_TRUE_RED` 与 `CrossFamilyPojoAccessContractTest` 对应断言 SHALL FAIL，
  随后逐字回退；在旧行为下仍通过的测试不算验真红。
- [x] 2.2 S2 `close-x3-exposed-batch-a`：按 S1 的 `--report` 清单收口前 3 个大文件，
  并收口 `scene-server/.../process/BattleService.java` 的 `joinBattle` 老玩家分支
  （`existing` 的 6 处 setter / getter 与 `battle.getPlayerInfos()`），
  具名入口落在 `scene-server/.../process/dao/` 下已有 `Process*QueryDao` / `*WriteDao` 文件。
  每个被编辑的 `.java` SHALL 恰好声明一个顶层类型、满足 A10（无 lambda / 匿名类 / 嵌套类型 / switch）、
  保持单类 <=2000 / 单方法 <=200 有效行；新增 dao 入口 SHALL 为 `@Inject` 实例方法、非 static、
  不带函数式参数。验证：`python scripts/ci/check_cross_family_pojo_access.py --self-test`、
  全 `check_all.py` 第 17 步（Baseline 只销项、不追加不抬高）、
  `python scripts/ci/check_process_layer_access.py --self-test` 与第 15 步、
  `python scripts/ci/check_di_single_track.py --self-test` 与第 18 步、
  `python scripts/ci/check_static_layer_methods.py --self-test` 与第 19 步、
  `python scripts/ci/check_hotswap_shape.py --all`、`python scripts/ci/check_java_size.py --all` 口径下无新违规；
  定向 `export JAVA_HOME=<JDK25 目录> && export PATH="$JAVA_HOME/bin:$PATH" &&
  mvn -pl scene-server "-Dtest=BattleServiceSelectRunePhaseTest,CrossFamilyPojoAccessContractTest" test`。
- [x] 2.3 S3 `close-x3-exposed-batch-b`：收口 `scene-server/.../process/` 后 4 个大文件，
  文件与落点按 S1 清单确定；验证同 2.2，并额外跑
  `python scripts/ci/check_cross_scope_dependency.py --self-test` 与第 14 步
  （`cross_scope_dependency_allowlist.txt` 不追加条目、不抬高计数）、
  `python scripts/ci/check_thread_ownership_no_lock.py --self-test` 与第 3 步。
- [x] 2.4 S4 `close-x3-exposed-batch-c`：收口其余暴露文件并销项至零；验证同 2.3，
  并确认 `joinBattle` 语义不变（选英雄阶段补位加入、离线重连标记、
  `BattleServiceSelectRunePhaseTest#joinBattleShouldAllowSelectingHeroBootstrapOnAskEnter` 仍绿）。
- [x] 2.5 S5 `finalize-x3-semantic-closure`：`scripts/ci/cross_family_pojo_access_allowlist.txt` 删除，
  第 17 步转纯全量硬门禁（`mode=full`、无基线读取、无销项分支），
  同步 `openspec/specs/cross-family-pojo-access-gate/spec.md` 与六处执行点、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.3 的现状收口说明；
  在归档说明里登记后续 change `semanticize-process-query-daos`（透传首参语义化）。
  验证：`python scripts/ci/check_cross_family_pojo_access.py --self-test`、
  全 `check_all.py` 19 步 exit=0、`openspec validate --changes --strict` /
  `openspec validate --specs`、`./mvnw -q test` 全库通过。
- [x] 2.6 每个子 change 完成后单独本地 commit（**不 push**，遵循
  `.codebuddy/rules/Git操作边界规则.md`），并在对应 tasks 文件与本节记录 commit hash。
  验证：`git log -1 --format=%H` 与归档目录一一对应，`git status` 无遗漏改动。

## 3. Scenario 验收对照（requirement → scenario → test）

- [x] 3.1 S17「X3 口径 SHALL 可回归」：`CrossFamilyPojoAccessContractTest` 与
  `check_cross_family_pojo_access.py --self-test` 的 `X3_UNKNOWN_METHOD_GREEN` /
  `X3_KNOWN_METHOD_TRUE_RED` 加上同名变量跨方法污染样本，测试名或短注释 SHALL 含 `S17`；
  由 2.1 交付并验证。
- [x] 3.2 S20「纯全量硬门禁 SHALL 可回归」：`CrossFamilyPojoAccessContractTest` 的
  `FULL_GATE_NO_BASELINE_GREEN` / `FULL_GATE_MODE_FULL_GREEN` 断言与
  `NO_BASELINE_READ_GREEN` 具名真红，测试名或短注释 SHALL 含 `S20`；
  修复期临时基线形态由 2.1 的语义锁锁定，收官形态由 2.5 验证（人为回添基线文件后第 17 步 SHALL FAIL）。
- [x] 3.3 S22「同名变量污染 SHALL 具名真红」：`X3_VAR_SHADOW_TRUE_RED` 用例与
  `CrossFamilyPojoAccessContractTest` 对应计数断言，测试名或短注释 SHALL 含 `S22`；
  验真红方法见 2.1（改回全文件覆盖后 SHALL FAIL）。
- [x] 3.4 S23「返回语句误解析 SHALL 具名真红」：`X3_RETURN_NOT_FIELD_GREEN` 类用例与语义锁断言，
  测试名或短注释 SHALL 含 `S23`；由 2.1 交付并验证。
- [x] 3.5 S24「泛型字段 getter SHALL 具名真红」：`X3_GENERIC_FIELD_GETTER_TRUE_RED` 用例与语义锁断言，
  测试名或短注释 SHALL 含 `S24`；验真红方法见 2.1（改回不含空格的字段正则后 SHALL FAIL）。
- [x] 3.6 S25「boolean 访问器 SHALL 具名真红」：`X3_BOOLEAN_IS_GETTER_TRUE_RED` 用例与语义锁断言，
  测试名或短注释 SHALL 含 `S25`；由 2.1 交付并验证。
- [x] 3.7 S26「joinBattle 老玩家分支 SHALL 可回归」：`BattleServiceSelectRunePhaseTest` 的
  joinBattle 相关用例与第 17 步 `--report` 零命中共同验收，测试名或短注释 SHALL 含 `S26`；
  由 2.2 交付并验证。
- [x] 3.8 S27「存量收口 SHALL 可回归」：第 17 步 `violations=0 mode=full`、
  基线文件不存在、`CrossFamilyPojoAccessContractTest` 形态锁，测试名或短注释 SHALL 含 `S27`；
  由 2.5 交付并验证。

## 4. 验收判据

- [x] 4.1 全库 X1 / X2 / X3 违规数为 0，第 17 步为纯全量硬门禁（无基线文件、无基线读取、无销项分支），
  `joinBattle` 老玩家分支无 `InBattlePojo` 接收者的方法调用。
  验证：`python scripts/ci/check_cross_family_pojo_access.py --report` 输出 `violations=0 mode=full`，
  记录命令、exit code、用例数与被测树 commit hash。
- [x] 4.2 `python scripts/ci/check_all.py` 全 19 步 exit=0、全库 `./mvnw -q test` exit=0、
  `openspec validate --changes --strict` 与 `openspec validate --specs` 通过；
  full mvn test SHALL 与定向测试基于同一 commit。
  勾选时记录：精确命令、exit code、测试用例数、被测树 commit hash。
- [x] 4.3 5 个 `.proto` 与只读外部源码零改动；第 3 步 16 条 / 第 13 步 8 条 calls=10 /
  第 15、16 步 mode=full / 第 18、19 步计数不变；本轮无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
  验证：`git diff --name-only <里程碑起点>..HEAD` 与 `check_all.py` 计数快照对比。
- [x] 4.4 本里程碑 change 目录移至 `openspec/changes/archive/` 并本地提交（未 push）。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出本地 commit hash。

## Workflow follow-up

- 后续子 change `semanticize-process-query-daos`：把 `Process*QueryDao` 的「pojo 透传首参」
  改为按主键定位的具名入口与不可变快照，不在本里程碑范围内。
- 归档前确认 `openspec validate --changes` 通过，且本轮文档 / 规则改动已提交。

## 5. 验收证据（2027-01-02）

- `python scripts/ci/check_all.py`：exit=0，全 19 步 ALL CHECKS PASSED（第 17 步
  `scanned=1555 violations=0 mode=full`）。
- `python scripts/ci/check_cross_family_pojo_access.py --self-test`：exit=0，cases=29 failed=0
  （含 `X3_VAR_SHADOW_TRUE_RED` / `X3_GENERIC_FIELD_GETTER_TRUE_RED` /
  `X3_BOOLEAN_IS_GETTER_TRUE_RED` / `X3_RETURN_NOT_FIELD_GREEN` /
  `FULL_GATE_NO_BASELINE_GREEN`）。
- `mvnw.cmd -pl scene-server test`：exit=0，Tests run: 1390, Failures: 0, Errors: 0。
- `mvnw.cmd -q test`（全库）：exit=0；`mvnw.cmd -pl scene-server -am test-compile -DskipTests`：exit=0。
- 语义锁 `mvnw.cmd -q -pl common -Dtest=CrossFamilyPojoAccessContractTest test`：exit=0。
- 验真红（S1）：临时把 `FIELD_RE` / Lombok 字段正则 / 变量映射改回旧形态，
  `--self-test` 报 6 个 FAIL（含 3 个新增具名真红）、契约测试 exit=1；逐字回退后 33/0 全绿。
- 被测树 commit：S1 `b4b790b16`、dao 前置 `813483616`、收口批次 `c398f9f17`；
  全库测试与全 19 步门禁基于 `c398f9f17`。
- 5 个 `.proto` 与只读外部源码零改动；本轮无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
