# central-jdbc-repositories Specification

## Purpose
定义 central 侧 CrudRepository 子接口的原生 JDBC 行为契约：12 个实现可实例化、代表性 CRUD 往返一致、DDL 表结构齐全，且装配链路 SHALL NOT 残留 null 占位或 abstract 方法。

## Requirements

### Requirement: central 12 个 CrudRepository 子接口 SHALL 有原生 JDBC 实现，SHALL NOT 以 null 占位装配

12 个 `CrudRepository` 子接口（实测数量，登记写 9 个）SHALL 各有 `Jdbc*Repository` 实现，覆盖全部标准方法与各自全部自定义派生查询方法；`CentralRuntimeBootstrap` SHALL 用 `jdbcTemplate(config)` 构造 8 个真实实现注入 `QuestBootstrap` / `GuildManager` / `InventoryManager` / `QuestManager`，SHALL NOT 保留任何 null 占位或「决策 9 缺口」措辞。

#### Scenario: S1 十二个实现可实例化且代表性 CRUD 往返一致

- **WHEN** 在临时 SQLite 库上建表并逐个构造 12 个 `Jdbc*Repository`
- **THEN** 12 个实现 SHALL 全部可实例化，且 `save` / `findById` / `count` / `findAll` 往返结果一致
- **AND** 定向测试 SHALL NOT 连接真实 MySQL

#### Scenario: S2 表结构齐全且无 null 占位

- **WHEN** 检查 `schema.sql` 与 `CentralRuntimeBootstrap` 源码
- **THEN** `schema.sql` SHALL 含 12 个实体对应的 11 张表 DDL（`User` / `Player` 共用 `players`），列名对齐 `@Column`
- **AND** `CentralRuntimeBootstrap` SHALL NOT 含 `new GuildManager(null` / `new QuestBootstrap(null` 等 null 占位，SHALL NOT 残留「决策 9」缺口措辞

#### Scenario: S3 接口方法完整且无 abstract 残留

- **WHEN** 反射检查 12 个实现类
- **THEN** 每个类 SHALL 覆盖其接口全部方法、无 abstract 方法残留
- **AND** `CrudRepository` 的全部标准方法 SHALL 由 `AbstractJdbcRepository` 统一提供
