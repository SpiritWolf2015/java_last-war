# Tasks

## 1. 门禁判据与语义锁

- [x] 1.1 修改 `scripts/ci/check_cross_scope_dependency.py`（落点 `scripts/ci/`，Python 跨平台）：把 `COLLECTION_RE` 扩为按「大写开头类型名 + 集合后缀 + `<`」识别，覆盖 `ImmutableList` / `ImmutableSet` / `ImmutableMap` / `ArrayList` / `HashMap` / `HashSet`；`IMMUTABLE_INIT_RE` 增 `Immutable(?:List|Set|Map)\.(?:copyOf|of)\(`，与既有 `List.copyOf` / `Map.copyOf` / `List.of` / `Collections.unmodifiableXxx` / `Collections.nCopies` 并列。验收 [S12]：`--report` 的 54 个目标 / 157 处引用与 46 条基线（契约对齐后实测）计数一致，`python scripts/ci/check_cross_scope_dependency.py` 输出 `violations=0`。
- [x] 1.2 在同一脚本补 `--self-test` 具名真红：`IMMUTABLE_LIST_RECOGNIZED_TRUE_RED`、`MUTABLE_ARRAYLIST_TRUE_RED`、`OLD_PREFIX_REGEX_TRUE_RED`（把集合识别改回旧 `\b(?:Map|List|Set...)` 形态后自测 FAIL、逐字恢复 GREEN）[S12]。验收：`python scripts/ci/check_cross_scope_dependency.py --self-test` 全绿；按任务说明制造真红时以非零码失败。
- [x] 1.3 修改 `common/src/test/java/com/gzc/just/play/last/war/common/layer/CrossScopeDependencyContractTest.java`：单一顶层类型 `CrossScopeDependencyContractTest`，A10 合规（无嵌套类型 / lambda / 方法引用 / switch）；S4 断言增 `ImmutableList` 识别与 `ImmutableList.copyOf` 初始化锁定，新增 `scenarioS11` / `scenarioS12` 方法名带 delta spec 相同引用 [S11][S12]。真红验证：把 `COLLECTION_RE` 改回旧正则后这两个方法 SHALL FAIL，逐字恢复后 GREEN。验收：`python scripts/ci/check_hotswap_shape.py --all` 与 `mvn -pl common -Dtest=CrossScopeDependencyContractTest test`。

## 2. 只读快照字段改造

- [x] 2.1 修改 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/GridNavMap.java`：单一顶层类型 `GridNavMap`（`final class implements ProcessDao`），3 个字段改为 `ImmutableList<Boolean>` / `ImmutableList<TriBlockDir>` / `ImmutableList<Boolean>`；`immutableBooleans` / `immutableTriBlocks` 返回 `ImmutableList`，`triCenterBlocked` 由构造期 `ArrayList` 转 `ImmutableList.copyOf`；构造器入参保留 `List<Boolean>` / `List<TriBlockDir>` 接口类型使 14 个测试构造点零改动。新增 import `com.google.common.collect.ImmutableList`（第三方组，Spotless `importOrder` 无需改）。A10 与规模约束：文件 <2000 有效行、单方法 <200 有效行，`python scripts/ci/check_java_size.py --all` 通过。业务运行态作用域：进程级只读快照（进程级全局 actor 发布，多条 battle actor 线程只读），SHALL NOT 加锁 / volatile / 原子类 / 并发容器，`python scripts/ci/check_thread_ownership_no_lock.py --self-test` 与 `check_all.py` 第 3 步通过。验收 [S11]：`--report` 中 `GridNavMap` 仍为 READONLY 且 `arrays=0`，`python scripts/ci/check_hotswap_shape.py --all` 通过。
- [x] 2.2 修改 `AStarPathFinder.java`（`final class implements ProcessService`）：`NDX` / `NDY` / `NCOST` 改 `static final ImmutableList<Integer>` 由 `ImmutableList.of(...)` 初始化，`.get(i)` 访问不变；J1 对泛型容器豁免。A10 与规模约束同 2.1。验收 [S11]：`mvn -pl scene-server -Dtest=TriBlockAStarApproximationTest,NavigationServiceTest test` 通过，该类型仍判发布后只读。
- [x] 2.3 修改 `NavMapSnapshot.java`（`class implements InBattlePojo`，Lombok `@Getter`）：`byMapId` 改 `ImmutableMap<Integer, GridNavMap>` 由 `ImmutableMap.copyOf` 初始化；`NavMapSnapshotService.get` / `size` 的 `.get` / `.size()` 调用语义不变。A10 与规模约束同 2.1。验收 [S11]：`mvn -pl scene-server -Dtest=NavMapFallbackCoverageTest test` 通过。实施中发现该文件登记在 `thread_ownership_contract_scope_allowlist.txt` 的契约作用域错位基线，改动触发 `CONTRACT_SCOPE_CHANGED`；按门禁要求把契约声明由 `InBattlePojo` 对齐为 `ProcessPojo`，同步改 `BattleLayerContractTest` 的 `batchC2` 断言（4→3 个 DTO）、销 `thread_ownership_contract_scope_allowlist.txt` 与 `cross_scope_dependency_allowlist.txt` 各 1 条，Javadoc 的 `Map#copyOf` 同步改为 `ImmutableMap#copyOf`。
- [x] 2.4 复核 14 个 `new GridNavMap(` 测试构造点无需改动（入参仍为 `List` 接口），确认 `MapFileNavMapLoader` / `GridNavMapFactory` 生产调用点编译通过。验收：`mvn -pl scene-server -am -DskipTests compile` 通过。

## 3. 现行文档与执行点措辞同步

- [x] 3.1 修改 `openspec/config.yaml` 的 context / design / tasks rules 共 4 处，把「`List.copyOf` / `Map.copyOf`」扩为 JDK 与 Guava `Immutable*` 并列措辞，SHALL NOT 删除既有 JDK 口径。验收 [S9 语义锁既有断言仍绿]：`openspec validate --changes` 通过，`grep` 复核 4 处均含 `Immutable`。
- [x] 3.2 修改 `.codebuddy/rules/BattleSession拆分开发规则.md` 的 J10 表格行与 4.1.3 How to apply、`.codebuddy/rules/线程归属与零额外加锁规则.md` 的 How to apply：补 Guava `ImmutableList` / `ImmutableMap` 口径，既有 J1~J9 条款与 Why / How to apply 结构不变。验收：两文件均含 `ImmutableList`，`CrossScopeDependencyContractTest` 的 S9 规则文档断言仍绿。
- [x] 3.3 修改 `.codebuddy/workflows/change-review.js` 的 `cross-scope-di` 维度、`.codebuddy/agents/{architecture-reviewer,rule-compliance-reviewer,java-implementer,hotswap-reviewer}.md` 检查表、`openspec/architecture-principles.md` 检查项 21：措辞补 Guava `Immutable*`，既有维度 key / 检查项编号不变。验收：`openspec validate --changes --strict`、`openspec validate --specs` 通过，移除任一注入点 SHALL 被既有语义锁检出；两份基线各销 1 条后 `thread-ownership` 第 3 步与 `cross-scope-dependency` 第 14 步均零违规。归档的 `openspec/changes/archive/2026-12-23-enforce-cross-scope-immutable-di-dep/` 文本 SHALL NOT 改动。

## 4. 集成验证与提交

- [x] 4.1 先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`，跑 `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、exit code、各步输出摘要、被测试树 commit hash。实测 `python scripts/ci/check_all.py` exit=0，14 步全过，第 14 步 `refs=157 targets=54 allowlist=46 violations=0`，第 3 步契约作用域交叉校验零违规；commit hash 见 4.4。
- [x] 4.2 跑定向回归 `mvn -pl scene-server -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=NavigationServiceTest,TriBlockAStarApproximationTest,TriBlockResetPosPrecisionTest,GameUnitMovementStabilityTest,MoveEffectInstantPathLandingTest,NavMapFallbackCoverageTest,GameUnitTest,CrossScopeDependencyContractTest test`，记录命令、exit code、用例数与 commit hash；实测 exit=0、75 个用例（含语义锁 12 例）、`HOTSWAP_PATCH_MODE=1` 下 5 处结构变更（4×P1 + 1×P6 implements）被正确阻断；commit hash 见 4.4；`HOTSWAP_PATCH_MODE=1` 下 `check_hotswap_structural_diff.py` SHALL 阻断本次 P1 结构变更，日常停服更新模式不受限。
- [x] 4.3 `openspec validate --changes adopt-guava-immutable-collections --strict` 与 `openspec validate --specs` 通过（186 passed / 0 failed），确认 S11 / S12 映射到 `scenarioS11` / `scenarioS12`；记录 exit code=0。
- [x] 4.4 本地 `git add` + `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；提交后 `git status --short` 为空。证据：见本次提交的 commit hash。commit message SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。

## Workflow follow-up

- tasks 全部勾选后、归档之前：本 change 不涉及 C++ 语义移植（纯 Java 类型表达与 CI 判据），按 `移植文档沉淀规则.md` 第 4 节在归档说明里注明「无 C++ 语义变更，不同步对应服务器知识库」，不派 doc-syncer。
- `openspec validate --changes` 通过后归档 change 并把 delta 的 ADDED requirement 同步到 `openspec/specs/cross-scope-di-immutability/spec.md`；归档由主 agent 单点执行。
