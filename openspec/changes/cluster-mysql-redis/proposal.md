## Why

归档 change `2026-11-24-wire-runtime-assembly` 的 `tasks.md:564-565` 登记「集群形态 `MySQLDataAccessService`（原生 JDBC）+ `RedisCacheService`（Jedis）实现，另开 change；当前 CLUSTER 分支按决策 3 显式失败」。用户裁定（2026-11-24）大工程组技术口径为「完整实现 + 可控门禁」，五项按依赖顺序分别建 change，本 change 为第 1 项（common 底座）。

开工前全库实测：

- `DataAccessService` 17 个方法、`UnifiedCacheService` 24 个方法，二者几乎无生产调用点（仅接口 / 实现 / 工厂 / 配置类），语义风险可控。
- `SQLiteDataAccessService` 实为 JPA `EntityManager` 实现（`@PersistenceContext` / `@Transactional` 残留），不能照抄；MySQL 实现 SHALL 用原生 JDBC。
- `common/pom.xml` 无 mysql-connector / jedis 依赖（root pom 的 dependencyManagement 已锁 8.0.33 / 5.0.2），需补依赖。
- `DeploymentModeFactory` 的 CLUSTER 分支抛 `UnsupportedOperationException`；7 个 `RuntimeBootstrap.start()` 各自拒绝非 ALL_IN_ONE；`DataAccessConfig.mysqlDataAccessService()` / `redisCacheService()` 返回 null 占位。
- `DeploymentModeTest.clusterFailsExplicitlyWithoutSilentFallback` 断言 CLUSTER 显式失败，SHALL 随实现订正。
- `ServerConfig.xml` 已有 `db.host` / `db.port` / `db.name` / `redis.host` / `redis.port` / `spring.datasource.*` 键。

## What Changes

- **完整实现**：新增 `MySQLDataAccessService`（原生 JDBC，覆盖 `DataAccessService` 全部方法，用 `jakarta.persistence` 注解做实体-表映射）与 `RedisCacheService`（Jedis，覆盖 `UnifiedCacheService` 全部方法，JSON 序列化对齐 `CaffeineCacheService`）。
- **配置注入**：连接参数从 `ServerConfig.xml` 快照在构造期读取（`ServerConfig` → `DeploymentModeFactory` 重载 → 实现类），SHALL NOT 返回 null 或静默降级（A4）。
- **接线**：`DeploymentModeFactory` 的 CLUSTER 分支构造两个实现；7 个 `RuntimeBootstrap` 删除 CLUSTER 拒绝；`DataAccessConfig` 去掉 null 占位；`AllInOneRuntimeBootstrap` 按 mode 显式构造并持有数据访问 / 缓存实现。
- **验收**：订正 `DeploymentModeTest`，新增 `ClusterModeServicesTest` 走可控门禁（不连真实 MySQL / Redis）。
- **不做**：其余四项缺口（robot 配置值、central Repository JDBC、scene @Inject、all-in-one 真实链路）另开 change；push。

## Capabilities

### New Capabilities

- `cluster-deployment`：CLUSTER 形态下数据访问与缓存实现的可观察验收。

### Modified Capabilities

（无）

## Impact

- **架构原则**：触碰 A2（业务实例由显式工厂构造，无 Spring 容器、配置构造期从 XML 读取）、A4（CLUSTER 实现后不返回 null、不静默降级到 SQLite / Caffeine，连接失败显式抛错）、A10（新增两个类各自一文件一主体，无 lambda / 匿名类 / 嵌套类型 / enum-switch；6 个 Bootstrap 删除分支并新增字段属 P1 结构变更，按 `JVM热更友好编码规范.md` §3.2 归停服更新）。A1 / A3 / A5 / A6 / A7 / A8 / A9 不触碰。
- **显式偏离**：`SQLiteDataAccessService` 的 JPA 残留不在本 change 清理（属另一主题），MySQL 实现按登记走原生 JDBC，不复用其 `EntityManager`。
- **代码**：新增 2 个实现类 + 1 个测试类；改 `common/pom.xml`、`DeploymentModeFactory`、`DataAccessConfig`、6 个 Bootstrap、`DeploymentModeTest`；约 12 个文件。
- **依赖**：`common` 补 mysql-connector-java 8.0.33 / jedis 5.0.2（版本由 root pom 管理）。
- **C++ 语义**：无变更，纯 Java 工程化；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **门禁**：定向 `mvn -pl common -Dtest=ClusterModeServicesTest,DeploymentModeTest test`、`python scripts/ci/check_all.py`、`check_hotswap_shape.py --all`、`openspec validate --changes/--specs`、`git diff --check`；真红验证。
- **提交**：单独本地 commit（不 push），change 保持活动直至五项全部收口。
