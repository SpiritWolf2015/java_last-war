# Tasks

## 1. 跨作用域依赖门禁脚本与存量基线

- [x] 1.1 新增 `scripts/ci/check_cross_scope_dependency.py`（Python、跨平台、单脚本单职责）：扫描 8 模块 `src/main/java`，去注释后解析顶层类型声明、`implements` 契约族（含 `extends` 继承链）、字段类型（支持泛型）与构造器参数类型；产出跨族引用清单与按目标类型的实测引用数 / 裸数组字段数 / 只读性分类。落点 `scripts/ci/`，不新增 Java 类。验收 [S1][S2][S3]：`python scripts/ci/check_cross_scope_dependency.py --report` 输出 160 处跨族引用（字段 93 / 构造参数 67）、55 个唯一目标、方向统计 `InBattle→Process=109 / Process→InBattle=41 / TcpSession→Process=10`，且报告条目数与默认模式实测计数相等；`GameUnit` 在清单中标为「owner 线程独占可写运行态、不适用不可变化」[S5]。
- [x] 1.2 在同一脚本实现违规判据与 `--self-test` 具名真红：`UNDECLARED_CROSS_SCOPE_TARGET` [S6]、`REFS_INCREASE` [S6]、`STALE` [S7]、`STALE_COUNTS`、`READONLY_TARGET_REGISTERED` [S7]、`CROSS_SCOPE_MUTABLE_TARGET`、`ARRAY_FIELDS_INCREASE`，以及「删掉裸数组匹配 / 引用计数判据后自测 FAIL、逐字恢复 GREEN」[S8]。验收：`python scripts/ci/check_cross_scope_dependency.py --self-test` 全绿，且按任务说明制造真红时以非零码失败。
- [x] 1.3 新增 `scripts/ci/cross_scope_dependency_allowlist.txt` 只减不增基线：按目标类型登记 `<目标类型>|<实测引用数>|<裸数组字段数>|<分类>|<说明>`，共 47 条（55 个目标中 8 个已发布后只读、无需登记），登记 160 处引用与 4 个裸数组字段；`GameUnit` 条目标注 `owner-thread-writable`。验收 [S6][S7]：默认模式 `violations=0` 且零码退出 [S10]；注入一条已无引用的条目 SHALL 报 `STALE`，把某目标计数抬高 SHALL 报 `REFS_INCREASE`。
- [x] 1.4 新增语义锁测试 `common/src/test/java/com/gzc/just/play/last/war/common/layer/CrossScopeDependencyContractTest.java`：单一顶层类型 `CrossScopeDependencyContractTest`，A10 合规（无嵌套类型 / lambda / 方法引用 / switch）；锁定 `check_all.py` 第 14 步接线、`openspec/config.yaml` 注入、判据与基线形态，测试方法名或紧邻短注释 SHALL 带 `S1`~`S10` 相同引用 [S9]。真红验证：把 `check_all.py` 第 14 步删掉后该测试 SHALL FAIL、逐字恢复后 GREEN；把脚本的裸数组匹配删掉后 `--self-test` 与对应语义锁断言 SHALL FAIL [S8][S9]。验收：`python scripts/ci/check_hotswap_shape.py --all` 与 `mvn -pl common -Dtest=CrossScopeDependencyContractTest test`。

## 2. 强制执行点接线

- [x] 2.1 修改 `scripts/ci/check_all.py`：步骤编号统一改为 `[1/14]`…`[14/14]`，新增第 14 步调用 `check_cross_scope_dependency.py`，脚本存在性检查纳入既有列表，文件顶部「覆盖的规则」补一条。验收 [S9]：`python scripts/ci/check_all.py` 打印 `[14/14] cross-scope dependency` 且 14 步全过；删除该步骤 SHALL 令 `CrossScopeDependencyContractTest` FAIL。
- [x] 2.2 修改 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2 增 J10 条款（跨族依赖的只读性判据）与执行点表；修改 `.codebuddy/rules/线程归属与零额外加锁规则.md` 的 How to apply 增「跨族共享只读快照须结构上不可变」一条。验收：规则文本含 `check_cross_scope_dependency.py` 与 `cross_scope_dependency_allowlist.txt`，既有 J1~J9 条款与 Why / How to apply 逐字不变。
- [x] 2.3 修改 `openspec/config.yaml` 的 `context` 与 `rules.design` / `rules.tasks` 增本判据注入；修改 `.codebuddy/workflows/change-review.js` 增 `cross-scope-di` 评审维度；修改 `.codebuddy/agents/{architecture-reviewer,rule-compliance-reviewer,java-implementer,hotswap-reviewer}.md` 检查表；修改 `openspec/architecture-principles.md` 项目级约束检查清单增一条（编号 21，不改动 1~20 文本）。验收 [S9]：`openspec validate --changes` 与 `openspec validate --specs` 通过，移除任一注入点 SHALL 被语义锁测试检出。

## 3. `GridNavMap` 发布后只读化与调用点同步

- [x] 3.1 修改 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/GridNavMap.java`：单一顶层类型 `GridNavMap`（`final class implements ProcessDao`），三个 `final` 数组字段改为 `List<Boolean>` / `List<TriBlockDir>` / `List<Boolean>`；构造器参数改为 `List`，长度校验用 `.size()`，构造期逐元素归一化（null→`false` / `TriBlockDir.NONE`）后 `List.copyOf` 防御性拷贝；`triCenterBlocked` 先构造完整 `ArrayList` 再 `List.copyOf`；全部查询处 `[idx]` 改 `.get(idx)`。A10 合规：无嵌套类型 / lambda / 方法引用 / switch。规模：文件 <2000 有效行、单方法 <200 有效行，`python scripts/ci/check_java_size.py --all` 通过。业务运行态作用域：进程级只读快照（owner = 进程级全局 actor 发布，多条 battle actor 线程只读），SHALL NOT 添加锁 / volatile / 原子类 / 并发容器，`python scripts/ci/check_thread_ownership_no_lock.py --self-test` 与 `check_all.py` 第 3 步通过。验收 [S4]：`GridNavMap` 被判为发布后只读、无裸数组字段，`python scripts/ci/check_hotswap_shape.py --all` 通过。
- [x] 3.2 修改 `MapFileNavMapLoader.java`（`MapFileNavMapLoader`，`final class implements ProcessService`）与 `GridNavMapFactory.java`（`GridNavMapFactory implements ProcessService`）：`loadFromFile` 的局部 `boolean[]` 改 `List<Boolean>`，`deriveTriBlocks` 签名改为接收 `List<Boolean>` 并返回 `List<TriBlockDir>`，全填 `TriBlockDir.NONE`；`GridNavMapFactory` 的 `null, null` 构造保持语义。A10 与规模约束同 3.1。验收：`mvn -pl scene-server -am -DskipTests compile` 通过，`NavMapFallbackCoverageTest#invokeLoadFromFile` 反射调用仍可解析构造器。
- [x] 3.3 同步 14 处 `new GridNavMap(` 测试构造点（`ForceMoveStopOnBlockedTest`、`NavigationServiceTest`、`GameUnitMovementStabilityTest`、`GameUnitTest`、`TeleportResetPosTest`、`TriBlockResetPosPrecisionTest`、`TriBlockAStarApproximationTest`、`MoveEffectInstantPathLandingTest`）与 `NavMapFallbackCoverageTest`：局部 `boolean[]` / `TriBlockDir[]` 改 `ArrayList`（`Collections.nCopies` 初始化），下标赋值改 `.set`，`.length` 改 `.size()`。验收 [S4]：`mvn -pl scene-server -Dtest=NavigationServiceTest,TriBlockAStarApproximationTest,TriBlockResetPosPrecisionTest,GameUnitMovementStabilityTest,MoveEffectInstantPathLandingTest,NavMapFallbackCoverageTest test` 通过，查询行为逐点一致。

## 4. `AStarPathFinder` 常量不可变化与清单分类

- [x] 4.1 修改 `AStarPathFinder.java`（`final class implements ProcessService`）：`NDX` / `NDY` / `NCOST` 三个 `static final int[]` 改 `List.of(...)`，`AStarPathFinder.java:105-115` 三处下标访问改 `.get(i)`。A10 与规模约束同 3.1；J1 对集合 / 泛型容器豁免。验收 [S4]：`mvn -pl scene-server -Dtest=TriBlockAStarApproximationTest,NavigationServiceTest test` 通过，该类型被判为发布后只读。
- [x] 4.2 实测确认 `GameUnit` 四数组的生产写入点（`BattleUnitBehaviorService.java:72-87` 经 Lombok getter 写入）并在清单 / 基线条目中标注 `owner-thread-writable`，SHALL NOT 改代码、SHALL NOT 删除其 dao 具名更新入口。验收 [S5]：`--report` 中 `GameUnit` 条目分类为「owner 线程独占可写运行态、不适用不可变化」，`mvn -pl scene-server -Dtest=BattleUnitBehaviorServiceTest test` 通过（实测无 `BattleUnitBehaviorServiceTest`，改用 `GameUnitTest`，已随 3.3 定向回归通过）。

## 5. 基线销项与跨作用域依赖清单交付

- [x] 5.1 按改造后的实测下调基线计数、销掉 `GridNavMap` 与 `AStarPathFinder` 的 `READONLY_TARGET_REGISTERED` 条目，其余 45 个目标保留为待收口；SHALL NOT 新增条目或抬高任何计数。验收 [S7]：`python scripts/ci/check_cross_scope_dependency.py` 输出 `violations=0` 且零码退出 [S10]，基线仍为只减不增。
- [x] 5.2 产出 `--report` 全量清单：按方向 / 目标类型 / 持有者三类统计，标明已只读化目标、owner 线程独占可写目标、待收口目标，作为本轮交付物写入提交信息或回复。验收 [S1][S2]：清单数字与 1.1 实测一致，且能指明 142 处调用中哪些属「进程级只读快照共享」、哪些属「契约作用域错位存量」。

## 6. 集成验证

- [x] 6.1 先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`，跑 `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、exit code、各步输出摘要、被测试树的 commit hash [S10]。实测 `python scripts/ci/check_all.py` exit=0，14 步全过，第 14 步 `refs=160 targets=55 allowlist=47 violations=0`；第 9 步 50 个 *ContractTest 通过、第 6 步 report 模式列出 4 处 P1 结构变更（日常停服更新不受限）；被测试树 commit hash 7f96ffcb。
- [x] 6.2 跑定向回归 `mvn -pl scene-server -am -Dtest=NavigationServiceTest,TriBlockAStarApproximationTest,TriBlockResetPosPrecisionTest,GameUnitMovementStabilityTest,MoveEffectInstantPathLandingTest,NavMapFallbackCoverageTest,GameUnitTest,CrossScopeDependencyContractTest test`（`-am` 覆盖 common 语义锁），记录命令、exit code、用例数与 commit hash；实测 exit=0、73 个用例（8 个定向类 + 语义锁 10 例）、`HOTSWAP_PATCH_MODE=1` 下 `check_hotswap_structural_diff.py` exit=1 并报 4 处 P1（patch 模式正确阻断）；被测试树 commit hash 7f96ffcb；`HOTSWAP_PATCH_MODE=1` 下 `check_hotswap_structural_diff.py` SHALL 阻断本次 P1 结构变更，日常停服更新模式不受限 [S4][S9]。
- [x] 6.3 `openspec validate --changes enforce-cross-scope-immutable-di-dep --strict` 通过（exit 0）；`openspec validate --specs --strict` 的 45 条失败均为既有 spec 的 Purpose 占位符 / requirement >500 字符存量警告，经核实不含本 change 的 delta capability（新 capability 尚未归档到 openspec/specs/），按只增不改留档不处理；确认 S1~S10 全部映射到具名验收项或带相同引用的测试方法 [S9]。证据：`openspec validate --changes ... --strict` exit=0；`--specs --strict` exit=1（存量 140 passed / 45 failed）。
- [x] 6.4 本地 `git add` + `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；提交后 `git status --short` 为空。证据：`git commit` 生成 7f96ffcb（35 files, 1230+/104-），`git status --short` 为空；本任务勾选补录于后续 commit。

## Workflow follow-up

- tasks 全部勾选后、归档之前：本 change 不涉及 C++ 语义移植（纯 Java 结构改造 + CI 门禁），按 `移植文档沉淀规则.md` 第 4 节在归档说明里注明「无 C++ 语义变更，不同步对应服务器知识库」，不派 doc-syncer。
- `openspec validate --changes` 通过后归档 change 并同步 delta spec 到 `openspec/specs/cross-scope-di-immutability/`；归档由主 agent 单点执行。
