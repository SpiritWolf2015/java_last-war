# sqlite-entity-table-bootstrap Specification

## Purpose

CentralServer 的 SQLite 启动建表契约：保证 all-in-one 运行库始终具备 schema.sql 声明的全部实体表，且启动壳建表清单与 schema.sql 不漂移，使匹配达成后的建战链路不因缺表中断。

## Requirements

### Requirement: CentralServer 启动初始化 SHALL 幂等保证所有实体表存在

启动壳的库初始化 SHALL 以 `CREATE TABLE IF NOT EXISTS` 创建 `schema.sql` 声明的全部实体表，已存在的旧库 SHALL 在下次启动时自动补齐缺失表，SHALL NOT 要求手工删库、SHALL NOT 改数据库路径、SHALL NOT 依赖人工预置库。

#### Scenario: 旧库启动补齐（S1）

- **WHEN** 对只含早期 15 张表的 SQLite 库执行启动壳的库初始化
- **THEN** `gameuser_hero` / `inventory` / `item_stack` / `quest_progress` / `item` / `guild` / `characters` / `quests` / `guild_member` 以及 `players` / `player_achievements` SHALL 全部存在，`SELECT * FROM gameuser_hero WHERE user_id = ?` SHALL 可执行
- **AND THEN** 重复执行初始化 SHALL 不报错、不丢已有数据
- **AND THEN** `SqliteEntityTableBootstrapTest` 的 S1 用例 SHALL 以「注释掉启动壳的实体表建表调用」验证真红

#### Scenario: 建表清单一致性（S2）

- **WHEN** 比对 `schema.sql` 与启动壳源码中 `CREATE TABLE IF NOT EXISTS` 的表名集合
- **THEN** 两者 SHALL 严格相等，任一处新增或遗漏表 SHALL 被门禁阻断
- **AND THEN** `SqliteEntityTableBootstrapTest` 的 S2 用例 SHALL 以「在 schema.sql 加表而启动壳不补」验证真红

### Requirement: 匹配达成后 SHALL 向 SceneServer 下发建战请求

匹配人数达到上限后，建战链路 SHALL 完成玩家可选英雄查询并把 `CreateBattle` 下发到 SceneServer，SHALL NOT 因数据库缺表中断；异常时房间 SHALL NOT 被当作已完成移除而不建战。

#### Scenario: 6/6 匹配建战链路（S3）

- **WHEN** ALL_IN_ONE 以 `./data/dev.db` 启动并达成一次 6/6 匹配
- **THEN** 运行日志 SHALL NOT 含 `no such table: gameuser_hero` 或 `no such table: quests`，SHALL NOT 含 `Failed to send CreateBattle to SceneServer`
- **AND THEN** `CreateBattle` SHALL 被下发且客户端 SHALL 进入选择英雄界面；启动后 `./data/dev.db` SHALL 含 24 张业务表
