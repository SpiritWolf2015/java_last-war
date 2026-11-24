## 背景与范围裁定

用户裁定（2026-11-24）：大工程组五项全部实施，每项独立 openspec change + 单独本地 commit，按依赖顺序逐批验证；本 change 为第 1 项「common 底座」，技术口径「完整实现 + 可控门禁」（补 DDL、CLUSTER 按 `ServerConfig.xml` 取连接参数、定向测试不连真实 MySQL / Redis）。其余四项（robot 配置值、central Repository JDBC、scene @Inject、all-in-one 真实链路）另开 change，本 change 不纳入。

## 决策 1：两个实现类的落点与完整度

- `MySQLDataAccessService` → `common/share/data/impl/`（与 `SQLiteDataAccessService` 同包，`ProcessService` 语义）。原生 JDBC（`java.sql.DriverManager` + `PreparedStatement`），SHALL NOT 引入 JPA / `EntityManager`。
- `RedisCacheService` → `common/share/cache/impl/`（与 `CaffeineCacheService` 同包）。Jedis 5.0.2，序列化沿用 `ObjectMapper`（String 直存、其它转 JSON），与 Caffeine 侧口径一致。
- 两个类 SHALL 覆盖接口全部方法（`DataAccessService` 17 个 / `UnifiedCacheService` 24 个），不留 TODO 桩、不返回 null 占位。

### 实体-表映射（原生 JDBC）

`common` 已有 `jakarta.persistence-api`，实体使用 `@Entity` / `@Table(name)` / `@Column(name)` / `@Id` / `@Transient`。映射约定：

- 表名：类上 `@Table(name=...)`，缺失时类名转 snake_case；
- 主键：带 `@Id` 的字段，缺失时名为 `id` 的字段；
- 列名：字段上 `@Column(name=...)`，缺失时字段名转 snake_case；`@Transient` 字段跳过；
- 值读写：`Field.setAccessible(true)` + `ResultSet.getObject` / `PreparedStatement.setObject`，枚举按 `Enum.name()`、时间类型按 `Timestamp` 转换。

`executeQuery(String, Class<T>, Object...)` 的 `query` 约定为**原生 SQL**（非 JPQL，因无调用点使用 JPQL），`params` 按序绑定；`resultClass` 为基本类型 / String 时取首列，否则按上述映射填充。`beginTransaction` / `commitTransaction` / `rollbackTransaction` 用 `Connection.setAutoCommit(false)` 与显式 commit / rollback；`executeInTransaction` 包装 `TransactionalOperation`。连接 SHALL 懒获取（构造期不连库），使可控门禁只构造不触网；连接失败 SHALL 抛运行时异常，SHALL NOT 静默返回空集合 / 0（A4）。

## 决策 2：连接参数来源与工厂重载

`ServerConfig.xml` 已有 `db.host=localhost` / `db.port=3306` / `db.name=lastwar` / `redis.host=localhost` / `redis.port=6379` / `spring.datasource.url|username|password`（后三者当前为空）。取值口径：

- MySQL：`spring.datasource.url` 非空时优先，否则拼 `jdbc:mysql://{db.host}:{db.port}/{db.name}`；用户名 / 密码取 `spring.datasource.username` / `password`；
- Redis：`redis.host` / `redis.port`；
- 均通过 `ServerConfigXml.textConfig / intConfig` 读取并显式传默认值，SHALL NOT 隐式兜底。

`DeploymentModeFactory` 保留原签名 `createDataAccess(DeploymentMode)` / `createCache(DeploymentMode)`（供既有测试与调用点），新增重载 `createDataAccess(DeploymentMode, ServerConfig)` / `createCache(DeploymentMode, ServerConfig)` 供启动壳传配置；无参版委托到重载、传入空配置快照（此时实现类用上述默认参数，仍不连库）。CLUSTER 分支 SHALL 返回 `new MySQLDataAccessService(config)` / `new RedisCacheService(config)`。

## 决策 3：7 处 Bootstrap 与 DataAccessConfig 接线

7 个 `RuntimeBootstrap.start()` 的 `if (mode != ALL_IN_ONE) throw ...` 是「CLUSTER 显式失败」的实现点，SHALL 删除该分支（改为允许 ALL_IN_ONE / CLUSTER 两种显式形态，仍拒绝其它值由 `resolveMode` 保证），并在类 Javadoc 把「CLUSTER 形态按决策 3 显式失败」订正为「CLUSTER 形态由 `DeploymentModeFactory` 构造 MySQL / Redis 实现」。各 Bootstrap SHALL NOT 因删除分支而引入双轨入口。

`AllInOneRuntimeBootstrap`（`--mode=CLUSTER` 主入口）SHALL 在 `start()` 内用工厂重载按 mode 构造并持有 `DataAccessService` / `UnifiedCacheService` 两个字段，供编排层使用；`autoStart=false` 时只构造不触网（可控门禁）。

`DataAccessConfig.mysqlDataAccessService()` / `redisCacheService()` 的 null 占位与 TODO SHALL 改为构造真实实现；`DeploymentModeTest.clusterFailsExplicitlyWithoutSilentFallback` SHALL 改为断言 CLUSTER 返回两个实现类且非 null。

## 决策 4：可控门禁测试

新建 `common/src/test/.../config/ClusterModeServicesTest.java`（`src/test`，按 `JVM热更友好编码规范.md` 豁免 A10 形态硬门禁，但仍 SHALL 一文件一主体、显式 `for` 循环、无 lambda / 匿名类 / 嵌套类型 / enum-switch）。四个 scenario：

- **S1**：`createDataAccess(CLUSTER)` / `createCache(CLUSTER)` 分别返回 `MySQLDataAccessService` / `RedisCacheService`，`getDatabaseType()` == MYSQL、`getCacheType()` == REDIS；`DataAccessConfig` 两个工厂方法非 null。
- **S2**：从 `ServerConfig` 快照读取的 jdbcUrl / username / password / redisHost / redisPort SHALL 与 XML 键一致（含 `spring.datasource.url` 优先路径）。
- **S3**：两个实现类 SHALL 覆盖接口全部方法（反射断言无 abstract 方法），且连接失败 SHALL 显式抛错、SHALL NOT 静默降级（指向 `127.0.0.1:1` 的不可达地址，不连真实中间件）。
- **S4**：7 个 `RuntimeBootstrap` 源码 SHALL NOT 含 `"CLUSTER deployment mode ... is not implemented yet"`，且 `AllInOneRuntimeBootstrap` SHALL 显式构造 CLUSTER 实现。

**真红验证**：分别把工厂 CLUSTER 分支改回抛异常、把 `DataAccessConfig` 改回 null、把某 Bootstrap 改回拒绝、把配置读取键改错，对应 scenario SHALL FAIL；恢复后 GREEN。

## Architecture Principles Compliance

| # | 判定 | 说明 |
|---|------|------|
| 1 SRP | 满足 | 两个实现类各只承担一种持久化 / 缓存语义；工厂只按形态分派 |
| 2 OCP | 满足 | 通过新增实现类与重载扩展，SHALL NOT 改接口签名 |
| 3 LSP | 满足 | 两个实现类可替换 `DataAccessService` / `UnifiedCacheService`，契约不变 |
| 4 DIP | 满足 | 启动壳依赖接口，具体类由工厂构造 |
| 5 ISP | 不适用 | 复用既有接口，不新增方法 |
| 6 LoD | 满足 | 实现类只访问自身配置与 JDBC / Jedis，不跨层反查 |
| 7 CARP | 满足 | 无继承关系新增，用组合持有连接配置 |
| 8 A1 BattleSession | 不适用 | 不触碰战斗逻辑 |
| 9 A2 业务单例与配置 | 满足 | 无 Spring 注解、无 `getInstance()`、无容器反查；配置构造期从 `ServerConfig.xml` 快照读取 |
| 10 A3 VirtualExecutors | 不适用 | 无异步线程 |
| 11 A4 Nacos / 配置兜底 | 满足 | CLUSTER 实现后 SHALL NOT 返回 null 或静默降级；连接失败显式抛错 |
| 12 A5 路由唯一归属 | 不适用 | 不触碰路由 |
| 13 A6 完整复刻与死代码 | 满足 | 无 C++ 移植语义；两个接口虽调用点少但属启动形态契约，按登记完整实现，SHALL NOT 留桩 |
| 14 A7 battle ID | 不适用 | 不触碰 ID |
| 15 A8 线格式 | 不适用 | 不触碰序列化协议（缓存 JSON 为进程内值序列化） |
| 16 A9 只读外部源码 | 满足 | 所有写入落在 `java_last-war/` 内 |
| 17 A10 一文件一主体 | 满足 | 新增 2 实现类 + 1 测试类各自单一顶层类型，显式 `for` 循环，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch |
| 18 A10 P1/P5/P6 | 满足 | 新增字段 / 方法属 P1 结构变更；本次按停服更新处理，`HOTSWAP_PATCH_MODE` 下由 `check_hotswap_structural_diff.py` 阻断 patch |

## Open Questions

- 无。连接参数、映射约定、接线点均按实测与用户裁定确定。
