## 1. 通用基类（决策 1）

> 新增 13 个 `.java` 均为单一顶层类型，SHALL NOT 含 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch；验证含 `python scripts/ci/check_hotswap_shape.py --all`。

- [x] 1.1 新建 `central-server/.../repository/AbstractJdbcRepository.java`：实现 `CrudRepository<T,I>` 全部标准方法 + `RowMapper<T>`，用 `jakarta.persistence` 注解反射映射，提供 protected `query` / `queryOne` / `queryScalar` / `update` / `table` / `idColumn` helper。
- [x] 1.2 `save` SHALL 用 `KeyHolder` 回填主键，`findAll(Pageable)` SHALL 返回 `PageImpl`，`getById` 缺失时 SHALL 显式抛错，SHALL NOT 返回 null 桩。

## 2. 12 个实现与 DDL（决策 2、3，spec S1 / S2 / S3）

- [x] 2.1 按接口同包新建 12 个 `Jdbc*Repository`，各自实现全部自定义派生查询方法（原生 SQL + 占位符绑定），SHALL NOT 留 TODO 桩。
- [x] 2.2 `schema.sql`：补齐 `characters` / `guild` / `guild_member` / `inventory` / `item` / `item_stack` / `quests` / `quest_progress` / `gameuser_hero` 等表，列名对齐实体 `@Column`，既有表与行尾保持不变。
- [x] 2.3 `User` / `Player` 共用 `players` 表按字段并集补列，SHALL NOT 自造新表拆分。

## 3. 接线与措辞（决策 4，spec S2）

- [x] 3.1 `CentralRuntimeBootstrap.start()`：复用 `jdbcTemplate(config)` 构造 8 个实现注入 4 个 Manager（另 4 个实现由各自 Service 消费），替换 `QuestBootstrap(null)` / `GuildManager(null,null,null)` / `InventoryManager(null,null,null)` / `QuestManager(null,null,...)` 全部 null 占位。
- [x] 3.2 类 Javadoc「已知缺口（决策 9）」与注释「9 个 Repository 接口去 JPA 后无实现」SHALL 订正为已接线。
- [x] 3.3 复核全库 `src/main` SHALL NOT 残留 `new GuildManager(null` 等 null 占位。

## 4. 验收测试（决策 5，spec S1 / S2 / S3）

- [x] 4.1 新建 `central-server/src/test/.../repository/CentralJdbcRepositoryTest.java`：单一顶层类型，三个 `@Test` 命名 `scenarioS1` ~ `scenarioS3` 并在 Javadoc 写明对应 requirement 标题，保证 requirement → scenario → test 可追溯；显式 `for` 循环，无 lambda。
- [x] 4.2 S1 用临时 SQLite 库（`@TempDir`）建表后逐个实例化 12 个实现并做 `save` / `findById` / `count` 往返；S2 静态扫描 `schema.sql` 表清单与 `CentralRuntimeBootstrap` 无 null 占位；S3 反射断言 12 个类无 abstract 方法残留。
- [x] 4.3 **真红验证**：分别删掉一个实现类、把某 Repository 的 SQL 改错、把 `CentralRuntimeBootstrap` 改回 null 占位，对应 scenario SHALL FAIL；恢复后 GREEN。

## 5. 验证（每个勾选须记录证据：命令、exit code、用例数、被测树 commit hash）

- [x] 5.1 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"` 后跑 `mvn -pl central-server -Dtest=CentralJdbcRepositoryTest test`。
- [x] 5.2 `python scripts/ci/check_all.py`（8 步）、`python scripts/ci/check_hotswap_shape.py --all`。
- [x] 5.3 `openspec validate --changes`、`openspec validate --specs`、`git diff --check`。
- [x] 5.4 改动文件编码 / 行尾终检：Java / sql 保持 CRLF、md 保持 LF、UTF-8 无 BOM；`git diff --stat` SHALL NOT 出现整文件重写。

## 6. 提交

- [x] 6.1 `git add` + 本地 `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；change 保持活动（五项全部收口前不归档）。
- [x] 6.2 归档说明预留：无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库。


## 验证证据（2026-11-24，Java 21）

被验证树基线 HEAD=9d877e8c0486f9926ab4d222ecbc91618187834e；本批 commit hash 见最终提交。

- 定向：`mvn -pl central-server -Dtest=CentralJdbcRepositoryTest test` → exit 0，
  BUILD SUCCESS，Tests run: 3 / Failures: 0 / Errors: 0 / Skipped: 0（S1 / S2 / S3）。
- 真红：3 个破坏点分别命中对应 scenario——
  `AbstractJdbcRepository.insertEntity` 的 INSERT 表名加 `broken_` 前缀 → `scenarioS1` ERROR
  （JDBC insert failed: broken_gameuser_hero）；
  `CentralRuntimeBootstrap` 改回 `new QuestBootstrap(null)` → `scenarioS2` FAIL
  （null placeholder / gap wording remains）；
  `JdbcUserRepository` 去掉 `implements UserRepository` 与 12 处 `@Override` → `scenarioS3` FAIL
  （repository must implement its interface）。
  三次均 `Tests run: 3`、Failures/Errors 各 1、exit 1；恢复后同命令 → exit 0、3 GREEN。
- 全库编译：`mvn -pl all-in-one -am test-compile` → exit 0，9 模块 SUCCESS。
- `python scripts/ci/check_all.py` → exit 0，8 步全通过：encoding 2865 / language 1548 /
  battle-no-lock 662 / hotswap-shape 1243 均 0 违规；第 5 步 structural diff files=48 changes=3
  （P1 报告，停服更新范围）；spotless:check / checkstyle:check / 契约测试全通过。
  首轮 checkstyle 报 4 条新增实现类 SQL 行 >120，已全部折行并复跑归零。
- `python scripts/ci/check_hotswap_shape.py --all` → exit 0，
  mode=all scanned=1243 / allowlist=0 / violations=0 / stale=0。
- `openspec validate --changes` → exit 0，15 passed / 0 failed（含本 change）；
  `openspec validate --specs` → exit 0，110 passed / 0 failed；`git diff --check` → exit 0。
- 全库 `src/main` 复核：`new GuildManager(null` 等 null 占位与「决策 9」缺口措辞清零
  （`CentralRuntimeBootstrap` 与 `CentralMiscConfiguration` 均已订正）。
- 编码 / 行尾终检：21 个改动文件，Java / sql 保持 CRLF、4 个 md 为 LF、UTF-8 无 BOM，
  `git diff --stat` 无整文件重写。
- 实施订正：`LocalDateTime` 由 `Timestamp` 改按 ISO `String` 读写（避免 SQLite 把 `Timestamp`
  存成毫秒 Long 导致 `mapRow` 反射写回失败），并同步订正 `JdbcUserRepository` 3 处时间区间查询参数；
  接线范围为 8 个实现注入 4 个 Manager，另 4 个由各自 Service 消费
  （其 Service 接线属独立缺口），design / spec / proposal / tasks 措辞已按实证订正。
