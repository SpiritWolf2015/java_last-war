# Proposal（修复匹配完成后无法进入选择英雄 UI）

## Why

Unity 客户端匹配人数已到 6/6，但界面没有切换到选择英雄。`logs/central-server.log`
2026-12-06 10:42:04 与 10:42:39 两次匹配各有一条真错误：

```
INFO  MatchmakingService - OnBattleMached: type=Nomal mapId=1001 players=1 aiRobots=5
INFO  MatchmakingService - createBattle: battleId=1, mapId=1001, players=[1021]
ERROR MatchmakingService - Failed to send CreateBattle to SceneServer
java.lang.IllegalStateException: JDBC query failed: SELECT * FROM `gameuser_hero` WHERE `user_id` = ?
Caused by: org.sqlite.SQLiteException: [SQLITE_ERROR] SQL error or missing database (no such table: gameuser_hero)
```

调用链实证（堆栈逐帧）：`MatchRoomNomal.update` → `MatchmakingService.onBattleMatched` →
`createBattle` → `sendCreateBattleToScene`（:529）→ `HeroOwnershipService.ownedHeroIds`（:52）
→ `JdbcUserHeroRepository.findByUserId`（:27）。异常被 `sendCreateBattleToScene` 的 catch
吞掉只打日志，`CreateBattle` 没有下发到 SceneServer；房间随即被
`[MatchListNomal] roomId=N finished and removed`，客户端收不到进战斗/选英雄消息，停在 6/6。

根因是**启动建表清单与实体表清单漂移**：

| 项 | 实测 |
|---|---|
| 运行库 | `ServerConfig.xml` 的 `sqlite.database.path=./data/dev.db`，实测 16 张表（15 张业务表 + `sqlite_sequence`） |
| 应有表 | `central-server/src/main/resources/schema.sql` 24 张 `CREATE TABLE IF NOT EXISTS` |
| 启动建表 | `JdbcStatusRepository.init()` 由 `CentralRuntimeBootstrap.start()`（:200）调用，其 `createSchema()` 只有早期 15 张表的 DDL |
| 缺口 | 9 张实体表 `gameuser_hero` / `inventory` / `item_stack` / `quest_progress` / `item` / `guild` / `characters` / `quests` / `guild_member` 从未被启动壳创建 |
| 旁证 | 同日志多次 `JDBC query failed: SELECT * FROM quests WHERE type = ?` → `no such table: quests`；`data/lastwar_dev.db` 与 `all-in-one/data/lastwar_dev.db` 有 25 张表，是人工用 schema.sql 建的，但运行时不指向它们 |
| 测试盲区 | `CentralJdbcRepositoryTest.scenarioS2` 只断言 `schema.sql` 文本含表 DDL，并用 `buildDdl()` 自建临时表，从未跑过 `JdbcStatusRepository.init()`，所以测试全绿而运行库缺表 |

即 `schema.sql` 于 change `2026-11-24-central-jdbc-repositories` 补齐 9 张实体表后，
启动壳的 DDL 清单没有同步；`CREATE TABLE IF NOT EXISTS` 只保证幂等、不保证「已存在的旧库补表」。

## What Changes

- `JdbcStatusRepository.init()` 增加一步实体表建表，补齐 9 张表，列名对齐实体 `@Column`
  与 `schema.sql`；全部 `CREATE TABLE IF NOT EXISTS`，旧库 `./data/dev.db` 下次启动自动补齐，
  不要求手工删库或预置库。
- 新增门禁测试：用临时 SQLite 库实际执行 `JdbcStatusRepository.init()`，断言 11 张 Repository
  依赖表全部存在；并锁定 `schema.sql` 的表集合与启动壳 DDL 表集合严格一致，防止再次漂移。
- 不改 `MatchmakingService`、`HeroOwnershipService`、任何 Repository、proto / 线格式、
  `ServerConfig.xml` 的库路径，也不把配置改指向人工建的 `lastwar_dev.db`。

## Capabilities

### New Capabilities
- `sqlite-entity-table-bootstrap`：CentralServer 启动初始化 SHALL 幂等保证所有实体表存在，
  且启动壳建表集合 SHALL 与 `schema.sql` 一致。

## Impact

- 触碰的架构原则/约束：**A2**（`JdbcStatusRepository` 是编译期 DI 图持有的 `ProcessDao`，
  生命周期由手写 `main()` 的启动壳显式 `init()` 调用，不引入 Spring 容器注解）；
  **A10**（改动文件仍是一文件一主体，新增方法不涉及 lambda / 匿名类 / switch，
  新增方法属停服更新的结构变更，patch 发布前须经 diff 审查）；
  **检查项 19/20**（`JdbcStatusRepository` 已声明 `ProcessDao`，新增的是实例方法内的局部
  DDL 清单，不新增 `static final` 常量；`createSchema` 已在 `java_size_allowlist.txt`
  登记为存量超 200 有效行方法，本轮**不增加其有效行数**，新 DDL 放独立方法）。
  其余 A1/A3–A9 不涉及。
- 改动面：`central-server` 1 个生产类、1 个新增测试类，以及 openspec 产物。
- 验收：启动日志 SHALL NOT 出现 `no such table: gameuser_hero` / `no such table: quests`；
  匹配 6/6 后 SHALL 出现 `CreateBattle` 下发成功且客户端进入选择英雄。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。
