# cluster-deployment Specification

## Purpose
定义 CLUSTER（MySQL + Redis）部署形态的可观察契约：数据访问与缓存由真实实现承担、连接参数构造期从 XML 读取、失败显式抛错，且各启动装配入口允许该形态启动，SHALL NOT 占位或静默降级。

## Requirements

### Requirement: CLUSTER 形态 SHALL 构造完整的数据访问与缓存实现，SHALL NOT 显式失败或返回 null

`DeploymentModeFactory` 在 `DeploymentMode.CLUSTER` 下 SHALL 返回 `MySQLDataAccessService` 与 `RedisCacheService` 实例，分别完整实现 `DataAccessService` 与 `UnifiedCacheService` 的全部方法；`DataAccessConfig.mysqlDataAccessService()` / `redisCacheService()` SHALL NOT 返回 null 占位，`getDatabaseType()` / `getCacheType()` SHALL 分别为 MYSQL / REDIS。

#### Scenario: S1 CLUSTER 工厂与配置类返回真实实现

- **WHEN** 以 `DeploymentMode.CLUSTER` 调用工厂与 `DataAccessConfig` 的四个创建入口
- **THEN** 返回值 SHALL 为 `MySQLDataAccessService` / `RedisCacheService` 实例且非 null
- **AND** 数据库 / 缓存类型 SHALL 为 MYSQL / REDIS，ALL_IN_ONE 仍 SHALL 返回 SQLite / Caffeine 实现

### Requirement: 连接参数 SHALL 在构造期从 ServerConfig.xml 读取，连接失败 SHALL 显式抛错

MySQL 的 jdbcUrl / 用户名 / 密码与 Redis 的 host / port SHALL 从 `ServerConfig` 快照读取（`spring.datasource.url` 非空时优先，否则由 `db.host` / `db.port` / `db.name` 拼装），缺失键 SHALL 使用显式默认值；实现类 SHALL NOT 在构造期连接中间件，连接失败时 SHALL 抛运行时异常，SHALL NOT 静默返回空集合 / 0 / null（A4）。

#### Scenario: S2 配置读取正确且不触网

- **WHEN** 以测试用 `ServerConfig` 快照构造两个实现并查询包级配置 getter
- **THEN** jdbcUrl / username / password / redisHost / redisPort SHALL 与快照键值一致
- **AND** 构造过程 SHALL NOT 发起任何网络连接

#### Scenario: S3 接口方法完整且失败显式

- **WHEN** 反射检查两个实现类，并以指向不可达地址的配置调用 I/O 方法
- **THEN** 两个类 SHALL 覆盖接口全部方法、无 abstract 方法残留
- **AND** 连接失败 SHALL 抛运行时异常，SHALL NOT 静默降级到 SQLite / Caffeine 或返回空值

### Requirement: 六个启动装配入口 SHALL 允许 CLUSTER 形态启动

7 个 `RuntimeBootstrap.start()` SHALL NOT 因 `mode == CLUSTER` 抛 `UnsupportedOperationException`；源码与 Javadoc SHALL NOT 残留「CLUSTER 未实现 / 决策 3 显式失败」措辞；`AllInOneRuntimeBootstrap` SHALL 按 mode 显式构造并持有数据访问 / 缓存实现，且可控门禁关闭网络自动启动时只构造不触网。

#### Scenario: S4 六处解禁且全库无残留

- **WHEN** 扫描 7 个 `RuntimeBootstrap` 与 `AllInOneRuntimeBootstrap` 源码
- **THEN** SHALL NOT 命中 `"CLUSTER deployment mode ... is not implemented yet"` 与「决策 3 显式失败」Javadoc
- **AND** `AllInOneRuntimeBootstrap` SHALL 含按 mode 构造两个实现的显式调用
