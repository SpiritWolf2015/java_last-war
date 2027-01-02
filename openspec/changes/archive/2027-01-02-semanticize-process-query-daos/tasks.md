# Tasks

## 1. 实证与论证

- [x] 1.1 复核 20 个 `Process*Dao` / 256 方法 / 1032 调用点规模、三条作用域约束
  （Dagger 作用域、第 14 步 J10 基线、规则 7），写入 `design.md` Context 与 D4。
  验证：`python scripts/ci/check_cross_scope_dependency.py --report` 与源码行号逐一对应。
- [x] 1.2 复核 delta spec 的 S28 / S29 与本节验收项映射。
  验证：`openspec validate semanticize-process-query-daos --strict` exit=0。

## 2. 语句式入口重命名

- [x] 2.1 按 D1 规则生成 `(旧名 -> 新名)` 映射，重命名 `scene-server/.../process/dao/`
  下 20 个 dao 的 256 个方法与窄接口声明；每个 `.java` SHALL 恰好一个顶层类型、满足 A10、
  保持单类 <=2000 / 单方法 <=200 有效行。
  验证：`mvnw.cmd -pl scene-server -am test-compile -DskipTests` exit=0；
  `python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_hotswap_shape.py --all`。
- [x] 2.2 全局替换 1032 处调用点与测试夹具，按目录分批提交（不 push）。
  验证：旧名残留 `grep` 为 0；每批 `mvnw.cmd -pl scene-server -am test-compile -DskipTests`；
  定向 `mvnw.cmd -pl scene-server test`（1390 用例）与全库 `mvnw.cmd -q test` exit=0。

## 3. 门禁与执行点

- [x] 3.1 新增 `scripts/ci/check_dao_statement_naming.py`：按 `implements ProcessDao`
  识别承载类，检 `public` 方法名前缀；纯全量硬门禁 + `--self-test` 具名真红。
  验证：`python scripts/ci/check_dao_statement_naming.py --self-test` 与 `--report` 零违规。
- [x] 3.2 接 `check_all.py` 第 20 步、新增 `DaoStatementNamingContractTest` 源码语义锁，
  注入六处执行点（`openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、
  四个 agent 检查表、`openspec/architecture-principles.md` 检查项、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.1）。
  验证：`python scripts/ci/check_all.py` 全 20 步 exit=0；
  `mvnw.cmd -q -pl common -Dtest=DaoStatementNamingContractTest test` exit=0。
  **语义锁真红验证**：临时把一个 `query*` 方法改回 `get*` 形态，第 20 步与语义锁 SHALL FAIL，
  逐字回退后 GREEN。

## 4. 验收判据

- [x] 4.1 S28「语句式命名 SHALL 可回归」与 S29「无基线形态」由 3.1 / 3.2 交付并验证，
  测试名或短注释 SHALL 含 `S28` / `S29`。
  验证：记录命令、exit code、用例数、被测树 commit hash。
- [x] 4.2 全 20 步 `ALL CHECKS PASSED`、全库 `mvnw.cmd -q test` exit=0、
  `openspec validate --changes --strict` 与 `--specs` 通过；
  第 3 步 16 条 / 第 13 步 8 条 calls=10 / 第 14 步 / 第 15-19 步计数不变；
  5 个 `.proto` 与只读外部源码零改动，本轮无 C++ 语义变更，不适用知识库回写。
- [x] 4.3 change 归档并本地提交（未 push），在归档说明登记 D4 的后续里程碑。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出本地 commit hash。

## 5. 验收证据（2027-01-02）

- `python scripts/ci/check_all.py`：exit=0，全 20 步 ALL CHECKS PASSED
  （第 20 步 `dao-statement-naming: scanned=1555 violations=0 mode=full`）。
- `python scripts/ci/check_dao_statement_naming.py --self-test`：cases=9 failed=0。
- `mvnw.cmd -pl scene-server test`：exit=0，Tests run: 1390, Failures: 0, Errors: 0。
- `mvnw.cmd -q test`（全库）：exit=0；`mvnw.cmd -pl scene-server -am test-compile -DskipTests`：exit=0。
- `mvnw.cmd -q -pl common -Dtest=DaoStatementNamingContractTest test`：exit=0。
- 验真红（3.2）：临时把一个 `queryX` 改回 `getX`、把脚本的具名真红用例名改掉，
  第 20 步 exit=1（violations=1）、语义锁 exit=1；逐字回退后 9/0 全绿。
- 规模门禁 `check_java_size.py --all`、风格 `checkstyle:check`、`spotless:check` 均通过；
  `bootstrapBattleWorldIfNeeded` 因排版折行触及 200 有效行上限，按规则拆出
  `syncHeroRuntimeStats` 私有方法，SHALL NOT 靠排版调整规避。
- 不可达结论（design D4）：按主键化需先做契约作用域对齐里程碑，本轮未改首参形态、
  未动 DI 图 / 线程归属 / 第 14 步基线。
- 5 个 `.proto` 与只读外部源码零改动；本轮无 C++ 语义变更，不适用知识库回写。
