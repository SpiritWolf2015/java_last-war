# Design（2026-12-06 · 修复匹配完成后无法进入选择英雄 UI）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 现象 | Unity 客户端 6/6 后未切选择英雄；`logs/central-server.log` 10:42:04 / 10:42:39 两条 `Failed to send CreateBattle to SceneServer` |
| 异常 | `IllegalStateException: JDBC query failed: SELECT * FROM gameuser_hero WHERE user_id = ?`，`Caused by: SQLiteException ... (no such table: gameuser_hero)` |
| 调用链 | `UpdateMatchMgrTask.run` → `MatchmakingService.updateMatchMgr` → `MatchMgr.update` → `MatchListNomal.update` → `MatchRoomNomal.update`(:230) → `onBattleMatched`(:353) → `createBattle`(:386) → `sendCreateBattleToScene`(:529) → `HeroOwnershipService.ownedHeroIds`(:52) → `JdbcUserHeroRepository.findByUserId`(:27) |
| 中断点 | `sendCreateBattleToScene` 内对每个真人调 `heroOwnershipService.ownedHeroIds(player.getPlayerId())` 填 `canUseHeroList`；DB 查询抛异常被 catch，只打 `Failed to send CreateBattle to SceneServer`，返回 false，`createBattle` 直接 return，后续 `registerBattleSnapshot` / `markPlayersAsync` / `BattleBaseInfo` / `BattleSeatPosInfo` 全不执行 |
| 房间状态 | 异常后 `[MatchListNomal] roomId=N finished and removed`，匹配 Room 被移除但战斗没建 |
| 旁证 | 同日志 3 次 `no such table: quests`（`SELECT * FROM quests WHERE type = ? ORDER BY level_required`） |
| 运行库 | `ServerConfig.xml:87` = `./data/dev.db`；`python sqlite3` 实测 16 张表（15 业务 + `sqlite_sequence`） |
| 应有表 | `schema.sql` 24 张 `CREATE TABLE IF NOT EXISTS`；`data/lastwar_dev.db`、`all-in-one/data/lastwar_dev.db` 为人工建的 25 表库，运行时不指向 |
| 缺表 | `gameuser_hero` `inventory` `item_stack` `quest_progress` `item` `guild` `characters` `quests` `guild_member` 共 9 张 |
| 启动接线 | `CentralRuntimeBootstrap.start()`(:200) `statusRepository.init()`；`JdbcStatusRepository.init()` = `enableForeignKeys / migratePasswordField / createSchema / migrateLegacyUsersTable / normalizePlayerSchema`；`createSchema()` 的 `List.of(...)` 只含早期 15 张表 |
| 测试盲区 | `CentralJdbcRepositoryTest.scenarioS2` 读 `schema.sql` 断言 11 张表 DDL 存在、`scenarioS1` 用 `buildDdl()` 自建临时表跑 CRUD；都不经过 `JdbcStatusRepository.init()` |
| 漂移来源 | change `2026-11-24-central-jdbc-repositories` 给 `schema.sql` 补 9 张实体表，启动壳 DDL 清单未同步；`schema.sql` 是 MySQL 语法（`AUTO_INCREMENT` / `ENGINE=InnoDB` / 内联 `INDEX` / 无 `IF NOT EXISTS` 的 `ALTER TABLE ADD COLUMN`），**不能**直接给 SQLite 执行 |
| 规模约束 | `JdbcStatusRepository.java` 843 行；`createSchema` 已登记 `java_size_allowlist.txt` 第 5 行（存量超 200 有效行），本轮 SHALL NOT 增加其有效行数 |
| 既有约束 | 日志英文、注释中文；`src/main/java` 一文件一主体、无 lambda / 匿名类 / switch；`ProcessDao` 单一契约、依赖单向 |

## 决策

### D1 · 在启动壳补 9 张 SQLite DDL，不复用 MySQL 语法的 schema.sql

`init()` 在 `createSchema()` 之后新增 `createEntityTables()` 调用；新方法内以
`CREATE TABLE IF NOT EXISTS` 的 SQLite DDL 补 9 张表，列名严格对齐实体 `@Column`
（`UserHero.user_id / hero_id / hero_end_time / hero_buy_time`、`QuestProgress.status` 用 TEXT
存枚举名等）与 `schema.sql` 的列名，不带 `AUTO_INCREMENT` / `ENGINE=` / 内联 `INDEX`。

理由：`schema.sql` 是 MySQL 方言，直接执行会在 SQLite 上失败；为它写方言转换层属于过度工程。
`IF NOT EXISTS` 保证幂等：新库一次建全、旧库只补缺的 9 张，不改 `./data/dev.db` 路径，
不要求用户手工删库，也不把配置改指向人工建的 `lastwar_dev.db`（那只是绕过，漂移仍在）。

### D2 · 新 DDL 放独立方法，绕开已登记的规模基线

`createSchema()` 一个有效行都不加，9 张表的 `List.of(...)` 放新的
`private void createEntityTables()`（约 110 行，远低于 200 有效行），由 `init()` 调用。
这样既不扩大已登记的违规方法，也不新增 `java_size_allowlist.txt` 条目。

### D3 · 新增门禁测试，锁住「启动壳真的建表」与「两份清单不漂移」

新增 `central-server/src/test/java/.../repository/SqliteEntityTableBootstrapTest.java`
（`src/test/java` 不进线上 JVM，形态门禁豁免；仍遵守一文件一主体与无 lambda / switch）。
落点选 `centralserver.repository` 包：被测类 `JdbcStatusRepository` 与夹具
`JdbcTestSupport` 同包，测试可直接用包级可见夹具，且 SHALL NOT 连接真实 MySQL。

两条判据：

- **S1 旧库启动补齐**：用 `JdbcTestSupport.newDataSource(tempDir)` 建空临时库，
  实例化 `JdbcStatusRepository` 并调 `init()`，再查 `sqlite_master` 断言
  `CentralJdbcRepositoryTest.EXPECTED_TABLES` 的 11 张表（含 `gameuser_hero` / `quests`）
  全部存在，且 `SELECT * FROM gameuser_hero WHERE user_id = ?` 可执行。
  真红方式：把 `init()` 里的 `createEntityTables()` 调用注释掉 → 该测试 SHALL FAIL。
- **S2 清单一致性**：分别正则提取 `schema.sql` 与 `JdbcStatusRepository.java` 源码中的
  `CREATE TABLE IF NOT EXISTS <name>` 集合，断言两者严格相等。
  真红方式：在 `schema.sql` 追加一张新表 DDL 但启动壳不补，或从启动壳删掉一条 DDL
  → 该测试 SHALL FAIL。这正好堵住本 bug 的成因（测试只查 schema.sql 文本、不查启动壳）。

### D4 · 不改异常吞掉逻辑

`sendCreateBattleToScene` 的 catch + 日志是既有失败可观测性手段，本轮不动；
修好表后异常不再发生。SHALL NOT 通过「给 ownedHeroIds 加 try/catch 返回空列表」绕过——
那样 `canUseHeroList` 为空，`IfCanSelectHero` 仍不认，客户端依旧进不了选英雄，属于掩盖症状。

### D5 · 验收口径

1. 真红验证：先注释 `createEntityTables()` 调用跑 `SqliteEntityTableBootstrapTest` 得
   `Failures: 1`，恢复后全绿；再临时在 `schema.sql` 加一张表验证 S2 真红后还原。
2. `mvn -pl central-server -Dtest=SqliteEntityTableBootstrapTest,CentralJdbcRepositoryTest test`。
3. 全量 `mvn test` + `python scripts/ci/check_all.py` 12 步 + `openspec validate --changes --specs`。
4. 运行实证：`python scripts/lastwar.py build` 生成 exec jar，带超时启动 `all-in-one`
   后查 `./data/dev.db` 表数（SHALL 为 24 张业务表 + `sqlite_sequence`），
   启动日志 SHALL NOT 含 `no such table`；按精确 pid 停止。

## Risks / Trade-offs

- **[两份 DDL 仍在]** 未在物理上合并成单一来源（MySQL 方言不兼容），改用 S2 集合一致性锁
  把漂移成本降到 CI 阻断，而不是引入方言转换器。
- **[范围]** 本轮只修建表漂移；`AllInOneRobotConfig` 的 `RobotClientProperties` NPE、
  `quests` 加载失败的历史告警（表补齐后即消失）、健康巡检日志刷屏不在本轮处理。
- **[热更]** 新增 `createEntityTables()` 属新增方法（P1 结构变更），随停服更新发布；
  若本轮走 patch，SHALL 由 `check_hotswap_structural_diff.py --patch-mode` 阻断并改为停服更新。

## 实施复核（2026-12-06 · 收尾前）

> 以下全部验证的被测改动树为本地 commit `6e940435`（基线 `6b8b84be`），仅本地提交、未 push。

- `JdbcStatusRepository.init()` 在 `createSchema()` 之后新增 `createEntityTables()` 调用；
  新方法以 9 条 SQLite `CREATE TABLE IF NOT EXISTS` 文本块补 `gameuser_hero` /
  `inventory` / `item_stack` / `quest_progress` / `item` / `guild` / `characters` /
  `quests` / `guild_member`，列名对齐 `@Column` 与 `schema.sql`。`createSchema()` 未改一行，
  `MatchmakingService` / `HeroOwnershipService` / Repository / `schema.sql` /
  `ServerConfig.xml` 均未改（git status 仅 1 个生产类 + 1 个新测试类 + change 产物）。
- 新增 `SqliteEntityTableBootstrapTest`：S1 实际跑 `init()` 并复现日志报错查询
  （`JdbcUserHeroRepository.findByUserId`），S2 正则比对两份建表清单。落地时先踩到两个坑并修正：
  新文件行尾须与存量一致（CRLF，否则 spotless 判整文件违规）；
  S2 正则须排除 `CREATE TABLE ... AS SELECT` 的 `players_backup` 备份表。
- 真红验证（两次均恢复后再跑绿）：
  1. 注释掉 `init()` 的 `createEntityTables()` → `Tests run: 2, Failures: 1`，
     `startup init() must create table: gameuser_hero`；
  2. `schema.sql` 临时追加 `red_verification_probe` 表 → `Tests run: 2, Failures: 1`，
     `startup bootstrap DDL SHALL cover exactly the tables declared in schema.sql`。
  两项均已还原，`git status` 无残留。
- 定向测试：`mvn -pl central-server "-Dtest=SqliteEntityTableBootstrapTest,CentralJdbcRepositoryTest" test`
  → exit=0，`Tests run: 5, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS。
- 门禁：`check_hotswap_shape.py --all`（scanned=1293 violations=0）、
  `check_java_size.py --all`（scanned=1293 allowlist=2 skipped=2 violations=0 stale=0）、
  `check_layer_hygiene.py`（scanned=1293 violations=0）、
  `python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes --specs` `158 passed, 0 failed`。
- 全量 `mvn test`：exit=0，8 模块 BUILD SUCCESS，用例数
  158 / 1288 / 24 / 15 / 228 / 13 / 18 / 16，合计 **1760**，0 failures / 0 errors。
- 运行实证：`python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build`
  BUILD SUCCESS（8 模块）；`run` 起 `all-in-one` 后 5 个业务端口全 OPEN，
  `./data/dev.db` 表数 **16 → 25**（24 张业务表 + `sqlite_sequence`，即补齐 9 张）；
  本次启动新增日志（all-in-one 4754 行起、central 448 行起）中
  `no such table` / `Failed to send CreateBattle` / `JDBC query failed` 命中数均为 **0**；
  按后台任务精确停止后 5 个端口全部释放，Nacos（pid 37472）未被误杀。
  客户端 6/6 后进入选择英雄界面需 Unity 侧联调触发，本环境无法触发客户端匹配，
  该项只记录服务端可观测部分，SHALL NOT 宣称已由本环境验证客户端表现。

## 架构原则合规对照（检查清单 1–20）

| # | 原则/约束 | 结论 |
|---|---|---|
| 1 | SRP | 触碰：`JdbcStatusRepository` 仍只做 players 状态存取与库初始化；新增方法只做「实体表建表」一件事，不塞业务逻辑 |
| 2 | OCP | 触碰：以新增 `createEntityTables()` 扩展初始化步骤，不改 `createSchema()` 与既有迁移逻辑 |
| 3 | LSP | 不涉及：无继承/子类替换 |
| 4 | DIP | 不涉及：依赖仍是构造器注入的 `JdbcTemplate`，未新增具体类型依赖 |
| 5 | ISP | 不涉及：`StatusRepository` / `ProcessDao` 契约不变 |
| 6 | LoD | 不涉及：未新增跨层访问 |
| 7 | CARP | 不涉及：不引入继承 |
| 8 | A1 BattleSession 边界 | 不涉及：不触碰 scene-server |
| 9 | A2 编译期 DI 图 / 无 Spring | 触碰且满足：`JdbcStatusRepository implements StatusRepository, ProcessDao`，由 `CentralRuntimeBootstrap.start()`(:200) 显式 `init()`；零 Spring 容器注解、零 `getInstance()`、零容器反查 |
| 10 | A3 VirtualExecutors | 不涉及：无异步/新线程 |
| 11 | A4 Nacos 无兜底 | 不涉及：不改服务发现 |
| 12 | A5 路由唯一归属 | 不涉及：不改消息路由 |
| 13 | A6 完整复刻 C++ | 不涉及：非 C++ 语义移植，是 Java 侧数据库初始化缺陷；按 `移植文档沉淀规则.md` 不同步服务器知识库 |
| 14 | A7 GUID | 不涉及 |
| 15 | A8 线格式 | 不涉及：不改 proto / msgpack / 帧格式 |
| 16 | A9 外部源码只读 | 满足：只读的是 `java_last-war` 内日志与源码，未写 `cpp_lastwar` / `unity_lastwar` |
| 17 | A10 一文件一主体 | 满足：改动 `JdbcStatusRepository.java` 仍单顶层类型；新增测试文件单顶层类型；无 lambda / 方法引用 / 匿名类 / 嵌套类 / switch（`List.of` + for 循环） |
| 18 | A10 P1/P5/P6 | 触碰：新增 1 个私有方法（P1 结构变更），随停服更新发布；patch 发布前 SHALL 经 diff 审查阻断；无枚举值/继承/字段变更 |
| 19 | J1~J4 四层卫生 | 满足：DDL 清单一律方法内局部变量，不新增 `static final` 常量（J1）；`JdbcStatusRepository` 已声明恰好一个 `ProcessDao`（J2/J3）；无 `transient`（J4） |
| 20 | 源文件规模 | 满足：`createEntityTables()` 独立方法约 110 有效行 < 200；`createSchema()` 有效行数不增、仍由 `java_size_allowlist.txt` 登记；类总有效行 < 2000；SHALL NOT 新增基线条目 |

新增类落点：`SqliteEntityTableBootstrapTest` 在
`central-server/src/test/java/com/gzc/just/play/last/war/centralserver/repository/`，
与被测类 `JdbcStatusRepository`（`centralserver.repository`，dao 层）同包；
属测试门禁，不是 `BattleSession拆分开发规则.md` 4.1 的战斗内四层落点，也不进线上 JVM。
