# Tasks（修复匹配完成后无法进入选择英雄 UI）

> 用户 2026-12-06 裁定：按 Java 服务器运行日志排查并修复该 bug。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 运行日志实证 `Failed to send CreateBattle to SceneServer` /
      `no such table: gameuser_hero`、调用链、旧库 16 表与 schema.sql 24 表差异（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/repository/JdbcStatusRepository.java`
      （dao 层 `centralserver.repository`）：`init()` 增 `createEntityTables()` 调用；新增
      `private void createEntityTables()`，以 `CREATE TABLE IF NOT EXISTS` 的 SQLite DDL 补 9 张实体表，
      列名对齐 `@Column` 与 `schema.sql`。`createSchema()` 一个有效行都不加。
      该文件仍只声明 `JdbcStatusRepository` 一个顶层类型（A10），无 lambda / 匿名类 / 嵌套类 /
      switch（`List.of` + for 循环）；`implements StatusRepository, ProcessDao` 不变（J2/J3），
      新增 DDL 清单为方法内局部变量、不新增 `static final` 常量（J1）、无 `transient`（J4）。
      规模：`createEntityTables()` < 200 有效行，`createSchema()` 有效行数不增、仍由
      `java_size_allowlist.txt` 登记，类有效行 < 2000；SHALL NOT 新增基线条目。
- [x] 1.2 新增 `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/repository/SqliteEntityTableBootstrapTest.java`
      （`src/test/java` 的 `centralserver.repository` 包，与被测类同包、复用 `JdbcTestSupport`）：
      - `scenarioS1_oldDatabaseGetsEntityTablesCreated`（对应 spec S1「旧库启动补齐」）：
        临时 SQLite 库上实际跑 `JdbcStatusRepository.init()`，断言 11 张 Repository 依赖表存在且
        `gameuser_hero` 可查，重复 init() 不报错。
        **真红验证**：注释掉 `init()` 里的 `createEntityTables()` 调用后该用例 SHALL FAIL
        （`no such table: gameuser_hero`），恢复后全绿。
      - `scenarioS2_bootstrapDdlMatchesSchemaSql`（对应 spec S2「建表清单一致性」）：
        正则提取 `schema.sql` 与 `JdbcStatusRepository.java` 的 `CREATE TABLE IF NOT EXISTS <name>`
        集合并断言相等。
        **真红验证**：在 `schema.sql` 临时追加一张新表 DDL 后该用例 SHALL FAIL，还原后全绿。
      该文件只声明 `SqliteEntityTableBootstrapTest` 一个顶层类型（A10），无 lambda /
      匿名类 / 嵌套类 / switch；`src/test` 不受源文件规模规范约束（规范只扫 `src/main/java`）。

## 2. 验证

- [x] 2.1 真红验证：按 1.2 的两条口径各制造一次缺口，记录 `Failures: 1`，恢复后定向测试全绿。
      命令：`mvn -pl central-server "-Dtest=SqliteEntityTableBootstrapTest,CentralJdbcRepositoryTest" test`
      → exit=0、`Tests run: 5, Failures: 0, Errors: 0, Skipped: 0`、BUILD SUCCESS；
      真红 1 注释 `createEntityTables()` → `Tests run: 2, Failures: 1`
      （`startup init() must create table: gameuser_hero`）；
      真红 2 `schema.sql` 加 `red_verification_probe` → `Tests run: 2, Failures: 1`
      （`startup bootstrap DDL SHALL cover exactly ...`），两者均已还原。
- [x] 2.2 形态与规模门禁：`python scripts/ci/check_hotswap_shape.py --all`
      （scanned=1293 violations=0）、`python scripts/ci/check_java_size.py --all`
      （scanned=1293 allowlist=2 skipped=2 violations=0 stale=0）、
      `python scripts/ci/check_layer_hygiene.py`（scanned=1293 violations=0），均 exit=0。
- [x] 2.3 `python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`（exit=0，含 spotless /
      checkstyle / 门禁测试 / check_docs / J1~J4 / java size），
      `openspec validate --changes --specs` `158 passed, 0 failed`（exit=0）。
- [x] 2.4 全量 `mvn test`（8 模块，与定向测试同一改动树）：exit=0、BUILD SUCCESS，
      各模块用例数 158 / 1288 / 24 / 15 / 228 / 13 / 18 / 16，合计 1760，
      0 failures / 0 errors（完整输出存 `/tmp/mvn-test-evidence.log`）。
- [x] 2.5 运行实证（对应 spec S3「6/6 匹配建战链路」的服务端可观测部分）：
      `python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build` BUILD SUCCESS；
      `run` 启动后 5 个业务端口全 OPEN，`./data/dev.db` 表数 16 → 25（24 业务表 +
      `sqlite_sequence`）；本次启动新增日志中 `no such table` /
      `Failed to send CreateBattle` / `JDBC query failed` 命中数均为 0；
      按后台任务精确停止后端口全释放、Nacos（pid 37472）未受影响。
      客户端 6/6 后进入选择英雄界面需 Unity 侧联调触发，本环境无法触发客户端匹配，
      该子项 SHALL NOT 记为已由本环境验证，由用户侧联调确认。
      （上述命令、exit code、用例数、表数与日志命中数的被测树 commit hash 见 design 实施复核。）

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-sqlite-entity-table-bootstrap -y` 同步主 spec，
      归档产物本地 commit（不 push）。
