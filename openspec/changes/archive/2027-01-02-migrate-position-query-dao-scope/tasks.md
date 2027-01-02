# Tasks

## 1. 单 dao 迁移

- [x] 1.1 新建 `scene-server/.../sceneserver/battle/world/PositionQueryDao.java`
  （`InBattleDao` + `@BattleScope` + `@Inject` 无参构造），删除旧
  `ProcessPositionQueryDao.java`；方法签名与语句式命名保持不变。
  验证：`mvnw.cmd -pl scene-server -am test-compile -DskipTests` exit=0；
  `check_hotswap_shape.py --all`、`check_java_size.py --all`。
- [x] 1.2 全局替换 154 处引用（旧 FQN / 类名 / 变量名 `processPositionQueryDao`），
  更新 `BattleCapabilityModule` 的 `@Provides` 绑定与测试夹具。
  验证：旧名残留 `grep` 为 0；`mvnw.cmd -pl scene-server test` 1390 用例全绿。

## 2. 判据面与执行点

- [x] 2.1 `check_dao_statement_naming.py` 加 `MIGRATED_QUERY_DAOS` 有限具名集合，
  `DaoStatementNamingContractTest` 计数锁与 `--self-test` 具名真红同步。
  验证：`--self-test` 全绿、第 20 步 `violations=0 mode=full`；
  **验真红**：把迁移承载者一个方法改回 `getX` 形态，第 20 步与语义锁 SHALL FAIL。
- [x] 2.2 执行点文字同步：`openspec/config.yaml`、规则 4.2.1、
  架构原则检查项 26、`change-review.js` 与四个 agent 检查表。
  验证：六处均含 `MIGRATED_QUERY_DAOS` 或迁移形态说明。

## 3. 验收

- [x] 3.1 第 3 步无 `CONTRACT_SCOPE_MISMATCH`、第 14 步 `allowlist=1` 不变、
  第 4/17/18/20 步计数零变化或只减不增。
  验证：`python scripts/ci/check_all.py` 全 20 步 `ALL CHECKS PASSED`，记录各步计数。
- [x] 3.2 全库 `mvnw.cmd -q test` exit=0、`openspec validate --changes --strict`
  与 `--specs` 通过；5 个 `.proto` 与只读外部源码零改动，不适用知识库回写。
- [x] 3.3 change 归档并本地提交（未 push），归档说明登记 D4 的批量推广落点清单。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出 commit hash。

## 4. 验收证据（2027-01-02）

- `mvnw.cmd -pl scene-server -am test-compile -DskipTests`：exit=0；旧名残留 grep 为 0。
- `python scripts/ci/check_all.py`：exit=0，全 20 步 ALL CHECKS PASSED。
  第 3 步 `contract-scope: declared=407 allowlist=11 violations=0`（无错位）、
  第 14 步 `refs=135 targets=39 allowlist=1 violations=0`、
  第 4 步 `points=410 ... violations=0`、第 17 步 `violations=0 mode=full`、
  第 18 步 `hits=0`、第 20 步 `violations=0 mode=full`。
- `python scripts/ci/check_dao_statement_naming.py --self-test`：cases=11 failed=0
  （新增 `MIGRATED_TRUE_RED` / `MIGRATED_GREEN`）。
- `mvnw.cmd -q test`（全库）：exit=0；`mvnw.cmd -pl scene-server test` 1390 用例全绿。
- 验真红（2.1）：临时把 `PositionQueryDao.queryX` 改回 `getX`、把 `MIGRATED_QUERY_DAOS`
  置空，第 20 步 exit=1（violations=1）、语义锁 exit=1；逐字回退后 11/0 全绿。
- 154 处引用、37 个 Java 文件更新；Dagger 生成代码由编译自动重建；
  5 个 `.proto` 与只读外部源码零改动，本轮无 C++ 语义变更，不适用知识库回写。

## 5. 归档说明（2027-01-02）

- 本 change 是订正论证 change `correct-process-dao-scope-argument` D3 的 P3 单 dao 完整样板：
  `ProcessPositionQueryDao` → `battle/world/PositionQueryDao`（`InBattleDao` + `@BattleScope`），
  验证「契约同族化 + 移包」可消除第 3 步规则 7 错位且第 14 步 J10 不新增条目。
- 样板结论：Dagger 编译通过，全 20 步与全库测试全绿；第 20 步以
  `MIGRATED_QUERY_DAOS` 有限具名集合保持对迁移承载者的语句式命名约束。
- 批量推广落点清单（design.md D4）：其余 19 个 `Process*Dao` 迁移时 SHALL 同步
  类名 / 变量名 / import、`BattleCapabilityModule` 的 `@Provides` 绑定、
  `MIGRATED_QUERY_DAOS` 与语义锁计数锁、六处执行点、规则 7 错位基线销项，
  每批单独本地 commit（不 push）。
- 首参按主键化仍是 D3 的最后一步，本轮未做。
