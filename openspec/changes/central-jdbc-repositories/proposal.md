## Why

归档 change `2026-11-24-wire-runtime-assembly` 的 `tasks.md:568` 与 `design.md` 决策 9 登记「central-server 9 个 `CrudRepository` 子接口的原生 JDBC 实现，另开 change」。实测为 **12 个**子接口（登记写 9 个），去 JPA 后均无实现类，`CentralRuntimeBootstrap` 以 null 占位装配 `QuestBootstrap` / `GuildManager` / `InventoryManager` / `QuestManager`，运行期触发相关业务会 NPE。用户裁定（2026-11-24）大工程组五项全部实施、每项独立 change，本 change 为第 3 项，技术口径「补 DDL + 可控门禁」。

开工前全库实测：

- `CrudRepository<T,I>` 是项目自造接口（16 个标准方法，含 `Page<T> findAll(Pageable)`），不是 Spring Data。
- 12 个接口共约 60 个自定义派生查询方法（`findByUsername`、`findTopRankedUsers`、`updateProgress`、`sumQuantitiesByInventoryId` 等）。
- 已有 `common/compat/JdbcTemplate`（自造，支持 `update` / `query` / `queryForObject` / `queryForList`）、`RowMapper`、`DriverManagerDataSource`、`JdbcTestSupport`（临时 SQLite 库）与 4 个 `*JdbcRepository` 模板可复用。
- `schema.sql` 现有 15 张表；`characters` / `guild` / `guild_member` / `inventory` / `item` / `item_stack` / `quests` / `quest_progress` / `gameuser_hero` 等实体表缺失。
- 12 个实体使用 `jakarta.persistence` 的 `@Table` / `@Column` / `@Id` / `@Transient` / `@Enumerated`，可做反射映射（`User` 与 `Player` 共用 `players` 表，属存量双实体同表）。

## What Changes

- **通用基类**：新增 `AbstractJdbcRepository<T,I>`，实现 `CrudRepository` 全部标准方法，用 `JdbcTemplate` + `jakarta.persistence` 注解反射做实体-表映射；自身实现 `RowMapper<T>`，SHALL NOT 引入 lambda / 匿名类 / 嵌套类型（A10）。
- **12 个实现**：每个接口一个 `Jdbc*Repository` 子类，实现其全部自定义方法（原生 SQL），落在对应 `repository` 包。
- **补 DDL**：`schema.sql` 补齐缺失实体表，列名对齐实体字段。
- **接线**：`CentralRuntimeBootstrap` 用 `jdbcTemplate(config)` 构造 8 个实现注入 4 个 Manager，替换全部 null 占位；另 4 个实现由各自 Service 消费（其 Service 接线属独立缺口）；缺口措辞订正。
- **验收**：`CentralJdbcRepositoryTest` 走临时 SQLite 库（可控门禁，不连真实 MySQL），断言 12 个实现可实例化、代表性 CRUD 可用、DDL 齐全、无 null 占位。
- **不做**：其余两项缺口（scene @Inject、all-in-one 真实链路）另开 change；push。

## Capabilities

### New Capabilities

- `central-jdbc-repositories`：central 12 个仓储原生 JDBC 实现的可观察验收。

### Modified Capabilities

（无）

## Impact

- **架构原则**：触碰 A2（实例由显式工厂构造、配置构造期从 XML 读取）、A9（不触碰只读外部源码）、A10（新增 13 个类各自一文件一主体，无 lambda / 匿名类 / 嵌套类型 / enum-switch）。A1 / A3 / A4 / A5 / A6 / A7 / A8 不触碰。
- **显式偏离**：`User` 与 `Player` 共用 `players` 表属存量设计，本 change 不改实体，DDL 按两实体字段并集建列，SHALL NOT 自造新表拆分。
- **代码**：新增 1 个基类 + 12 个实现 + 1 个测试；改 `schema.sql`、`CentralRuntimeBootstrap`、`CentralMiscConfiguration`；另含 openspec 产物 4 个 md。
- **C++ 语义**：无变更，纯 Java 工程化；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **门禁**：定向 `mvn -pl central-server -Dtest=CentralJdbcRepositoryTest test`、`python scripts/ci/check_all.py`、`openspec validate --changes/--specs`、`git diff --check`；真红验证。
- **提交**：单独本地 commit（不 push），change 保持活动直至五项全部收口。
