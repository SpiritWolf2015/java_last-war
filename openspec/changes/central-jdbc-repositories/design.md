## 背景与范围裁定

用户裁定（2026-11-24）：大工程组五项全部实施，每项独立 openspec change + 单独本地 commit，按依赖顺序逐批验证；本 change 为第 3 项，口径「补 DDL + 可控门禁」。其余两项（scene @Inject、all-in-one 真实链路）另开 change。

## 决策 1：通用基类与映射

- `AbstractJdbcRepository<T,I>` → `central-server/.../centralserver/repository/`，实现 `CrudRepository<T,I>` 与 `RowMapper<T>`（后者不是四层契约，不违反 4.2）。
- 构造器 `(JdbcTemplate, Class<T>)`；用 `jakarta.persistence` 注解反射：表名取 `@Table.name`（否则类名 snake_case），主键取 `@Id`（否则 `id`），列名取 `@Column.name`（否则字段名 snake_case），`@Transient` / `static` / Java `transient` 跳过，`@Enumerated` 按 `Enum.name()` 读写，`LocalDateTime` 按 ISO `String` 读写（与 `JdbcStatusRepository` 一致，避免 SQLite 驱动把 `Timestamp` 存成毫秒 Long）。
- `mapRow(ResultSet,int)` 用 `ResultSetMetaData.getColumnLabel(i)` 归一化（去下划线、小写）匹配字段列名，缺列跳过；`jdbcTemplate.query(sql, this, args)` 直接把本类当 RowMapper，SHALL NOT 用 lambda / 匿名类 / 嵌套类型。
- 标准方法全部实现：`save` 按主键是否为 0/null 决定 INSERT / UPDATE（INSERT 用 `Statement.RETURN_GENERATED_KEYS` 回填主键）；`findAll(Pageable)` 用 `PageImpl`；`flush` / `saveAndFlush` 为显式空操作（无 JPA 一级缓存）；`getById` 委托 `findById` 并在缺失时抛错。
- 提供 protected helper：`query(sql,args)` → `List<T>`、`queryOne(sql,args)` → `Optional<T>`、`queryScalar(sql,Class,args)` → 标量、`update(sql,args)` → int、`table()` / `idColumn()`，供 12 个子类实现自定义方法。

## 决策 2：12 个子类与自定义方法

每个 `Jdbc*Repository extends AbstractJdbcRepository<实体,Long> implements XxxRepository`，落在接口同包（避免新增包）。约 60 个自定义方法用 **原生 SQL** 实现（不是 JPQL）：`findByXxx` → `SELECT * ... WHERE col = ?`，`countByXxx` / `sumXxx` → `SELECT COUNT(*) / SUM(...)`，`updateXxx` → `UPDATE ... SET ... WHERE ...`，`deleteByXxx` → `DELETE ... WHERE ...`，排序 / 区间 / TopN 用 `ORDER BY` / `BETWEEN` / `LIMIT`。所有参数经占位符绑定，SHALL NOT 字符串拼接外部值。

`UserRepository` 与 `CentralPlayerRepository` 都指向 `players` 表，按各自实体字段映射（DDL 取并集），SHALL NOT 自造新表。

## 决策 3：DDL 与可控门禁

`schema.sql` 补齐 `characters` / `guild` / `guild_member` / `inventory` / `item` / `item_stack` / `quests` / `quest_progress` / `gameuser_hero` 等表，列名对齐 `@Column(name)`；既有 15 张表保持不动，`players` 表按 `User` / `Player` 字段并集补列。定向测试用 `JdbcTestSupport.newDataSource(tempDir)` 建临时 SQLite 库，执行 DDL 后逐个实例化 12 个 Repository 并做 `save` / `findById` / `count` / `findAll` 代表性 CRUD，SHALL NOT 连接真实 MySQL。

## 决策 4：接线与措辞

`CentralRuntimeBootstrap.start()` 复用已有 `jdbcTemplate(config)`，构造 8 个 `Jdbc*Repository` 注入 `QuestBootstrap` / `GuildManager` / `InventoryManager` / `QuestManager`；另 4 个（`UserRepository` / `UserHeroRepository` / `PlayerAchievementRepository` / `CharacterRepository`）由各自 Service 消费，其 Service 接线属独立缺口，SHALL NOT 保留任何 null 占位；类 Javadoc 的「已知缺口（决策 9）」与中文注释「9 个 Repository 接口去 JPA 后无实现」SHALL 订正为已接线。

## 决策 5：验收测试

新建 `CentralJdbcRepositoryTest`（`src/test`，A10 形态豁免但仍一文件一主体、显式 `for` 循环、无 lambda）。三个 scenario：

- **S1**：临时库上 12 个实现全部可实例化且 `save` / `findById` / `count` 往返一致。
- **S2**：`schema.sql` SHALL 含 11 张实体表 DDL（`User` / `Player` 共用 `players`）；`CentralRuntimeBootstrap` 源码 SHALL NOT 含 `new GuildManager(null` 等 null 占位。
- **S3**：12 个实现类 SHALL 覆盖接口全部方法（反射无 abstract 残留），且 `CrudRepository` 17 个标准方法由基类提供。

**真红验证**：分别删掉一个实现类、把某 Repository 的 SQL 改错、把 `CentralRuntimeBootstrap` 改回 null 占位，对应 scenario SHALL FAIL；恢复后 GREEN。

## Architecture Principles Compliance

| # | 判定 |
|---|------|
| 1 SRP | 满足：基类只做通用 CRUD 与映射，12 个子类只做各自派生查询 |
| 2 OCP | 满足：通过继承基类扩展，SHALL NOT 改接口契约 |
| 3 LSP | 满足：12 个实现可替换对应 `CrudRepository` 子接口 |
| 4 DIP | 满足：启动壳依赖接口，具体类由显式工厂构造 |
| 5 ISP | 满足：不新增接口方法 |
| 6 LoD | 满足：Repository 只访问 `JdbcTemplate` 与自身实体 |
| 7 CARP | 满足：用组合持有 `JdbcTemplate`，继承仅用于复用通用 CRUD |
| 8 A1 BattleSession | 不适用 |
| 9 A2 业务单例与配置 | 满足：无 Spring 注解 / `getInstance()` / 容器反查；`JdbcTemplate` 由启动壳从 XML 路径显式构造 |
| 10 A3 VirtualExecutors | 不适用 |
| 11 A4 Nacos / 配置兜底 | 满足：SHALL NOT 返回 null 占位或静默降级 |
| 12 A5 路由唯一归属 | 不适用 |
| 13 A6 完整复刻与死代码 | 满足：无 C++ 移植语义；12 个接口全部实现，SHALL NOT 留桩 |
| 14 A7 battle ID | 不适用 |
| 15 A8 线格式 | 不适用 |
| 16 A9 只读外部源码 | 满足：所有写入落在 `java_last-war/` 内 |
| 17 A10 一文件一主体 | 满足：13 个新类各自单一顶层类型，显式 `for` 循环，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch |
| 18 A10 P1/P5/P6 | 满足：新增类与字段属 P1 结构变更；本次按停服更新处理，patch 前由 diff 审查阻断 |

## Open Questions

- 无。映射约定、DDL、接线点与验收方式均按实测与用户裁定确定。
