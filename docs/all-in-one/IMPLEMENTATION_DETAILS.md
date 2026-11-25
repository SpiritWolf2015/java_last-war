# All-in-One 开发模式实现细节

> **2026-11-25 现状说明（生效口径以本段为准，本文其余内容为早期形态记录，按只增不改保留）**
> 本工程已去除 Spring Boot（含 Spring Cloud / Spring Cloud Alibaba）依赖，改为「Java 21 + Netty 4.1.115.Final
> + 编译期 Dagger 2.51.1 DI 图 + 原生 Nacos `NamingService`（Nacos-only，无静态兜底）」的目标态；
> 无 Servlet / Tomcat / HTTP 端口。启动配置由 XML 提供：`common/src/main/resources/ServerConfig.xml`
> （由 `common/config/ServerConfigXml` 读取），SHALL NOT 使用 `application*.yml` / `application*.properties`。
> 每个模块由手写 `main()` 完成「读配置 → 显式装配 → 启动 → 关闭」，容器生命周期回调已全库清零。
> 可执行产物为 `<模块>-1.0.0-exec.jar`（maven-shade-plugin，classifier=exec），启动形如
> `java -jar <模块>/target/<模块>-1.0.0-exec.jar --mode=ALL_IN_ONE`；all-in-one 另支持 `--mode=CLUSTER`。
> 端口（`Xxx.server.port` 键）：login 31001 / gate 40001 / scene 50001 / central 60001 / balance 7001。
> 模块固定 8 个：common / scene-server / gate-server / login-server / central-server / balance-server /
> robot-client / all-in-one；`integration-test` 空壳模块已删除，`test-client` 不存在（实际为 robot-client）。
> 换算：`application*.yml` → `ServerConfig.xml`；`mvn spring-boot:run` / `--spring.profiles.active=...`
> → `java -jar <模块>-1.0.0-exec.jar --mode=ALL_IN_ONE`；Spring 容器注解 → 显式工厂 / Dagger 图；
> 8081–8085 → 31001 / 40001 / 50001 / 60001 / 7001。
> 本文早期基于 Spring Boot 的描述已不适用于当前代码；完整生效口径见 `README.md`、`CODEBUDDY.md` 与代码。


## 架构设计

### 核心组件

```
All-in-One 开发模式架构
├── 统一数据访问层 (DataAccessService)
│   ├── SQLiteDataAccessService (开发环境)
│   └── JpaDataAccessService (生产环境)
├── 统一缓存服务层 (UnifiedCacheService)
│   ├── CaffeineCacheService (开发环境)
│   └── RedisCacheService (生产环境)
├── 自动配置模块 (DevAllInOneAutoConfiguration)
└── 控制器层 (AllInOneController)
```

### 接口设计

#### DataAccessService 统一数据访问接口
```java
public interface DataAccessService<T, ID> {
    T save(T entity);
    Optional<T> findById(Class<T> entityClass, ID id);
    List<T> findAll(Class<T> entityClass);
    void deleteById(Class<T> entityClass, ID id);
    boolean existsById(Class<T> entityClass, ID id);
}
```

#### UnifiedCacheService 统一缓存接口
```java
public interface UnifiedCacheService {
    <T> void put(String key, T value, Duration ttl);
    <T> T get(String key, Class<T> type);
    void remove(String key);
    boolean contains(String key);
    void clear();
}
```

## 实现原理

### 1. Profile 机制

Spring Profile 是实现环境切换的核心机制：

```java
@Configuration
@Profile("dev-all-in-one")
public class DevAllInOneAutoConfiguration {
    // 开发环境特定的Bean配置
}
```

### 2. 条件装配

通过`@ConditionalOnProperty`和`@ConditionalOnMissingBean`实现条件装配：

```java
@Bean
@ConditionalOnProperty(name = "spring.profiles.active", havingValue = "dev-all-in-one")
public DataAccessService sqliteDataAccessService() {
    return new SQLiteDataAccessService();
}
```

### 3. SQLite 适配

#### 数据库方言配置
```java
@Bean
@Profile("dev-all-in-one")
public LocalContainerEntityManagerFactoryBean entityManagerFactory() {
    // 配置SQLite方言
    properties.setProperty("hibernate.dialect", 
        "org.hibernate.community.dialect.SQLiteDialect");
}
```

#### 连接池配置
```java
@Bean
@Profile("dev-all-in-one")
public DataSource dataSource() {
    // SQLite连接池配置
    return DataSourceBuilder.create()
        .driverClassName("org.sqlite.JDBC")
        .url("jdbc:sqlite:./data/lastwar_dev.db")
        .build();
}
```

### 4. Caffeine 缓存实现

#### 缓存配置
```java
@Bean
@Profile("dev-all-in-one")
public CacheManager cacheManager() {
    CaffeineCacheManager cacheManager = new CaffeineCacheManager();
    cacheManager.setCaffeine(Caffeine.newBuilder()
        .maximumSize(10000)
        .expireAfterWrite(Duration.ofMinutes(5))
        .expireAfterAccess(Duration.ofMinutes(3)));
    return cacheManager;
}
```

#### 统一缓存服务
```java
@Service
@Profile("dev-all-in-one")
public class CaffeineCacheService implements UnifiedCacheService {
    
    @Autowired
    private CacheManager cacheManager;
    
    @Override
    public <T> void put(String key, T value, Duration ttl) {
        Cache cache = cacheManager.getCache("default");
        cache.put(key, value);
    }
}
```

## 配置文件结构

### 多环境配置

```
src/main/resources/
├── application.yml                    # 通用配置
├── application-dev-all-in-one.yml    # 开发环境配置
└── application-prod.yml              # 生产环境配置
```

### 配置继承关系

```yaml
# application.yml (基础配置)
spring:
  application:
    name: last-war-server
  
# application-dev-all-in-one.yml (开发环境)
spring:
  profiles: dev-all-in-one
  datasource:
    driver-class-name: org.sqlite.JDBC
    url: jdbc:sqlite:./data/lastwar_dev.db

# application-prod.yml (生产环境)  
spring:
  profiles: prod
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://localhost:3306/lastwar
```

## 数据迁移策略

### 开发到生产的数据迁移

```java
@Service
public class DataMigrationService {
    
    @Autowired
    @Qualifier("sqliteDataAccessService")
    private DataAccessService devDataService;
    
    @Autowired
    @Qualifier("jpaDataAccessService") 
    private DataAccessService prodDataService;
    
    public void migrateData() {
        // 从SQLite迁移到MySQL
        List<Player> players = devDataService.findAll(Player.class);
        players.forEach(prodDataService::save);
    }
}
```

### 数据库脚本管理

```sql
-- SQLite 建表脚本 (dev-all-in-one)
CREATE TABLE IF NOT EXISTS players (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    level INTEGER DEFAULT 1
);

-- MySQL 建表脚本 (prod)
CREATE TABLE IF NOT EXISTS players (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    level INT DEFAULT 1
);
```

## 性能优化

### SQLite 性能调优

```yaml
spring:
  jpa:
    properties:
      hibernate:
        # 启用WAL模式提高并发性能
        connection.journal_mode: WAL
        # 设置WAL检查点间隔
        connection.wal_autocheckpoint: 1000
        # 禁用外键约束检查
        connection.foreign_keys: false
        # 设置同步模式
        connection.synchronous: NORMAL
```

### Caffeine 缓存优化

```java
@Bean
public Caffeine<Object, Object> caffeineConfig() {
    return Caffeine.newBuilder()
        .initialCapacity(1000)
        .maximumSize(10000)
        .expireAfterWrite(Duration.ofMinutes(10))
        .expireAfterAccess(Duration.ofMinutes(5))
        .recordStats();  // 启用统计信息
}
```

## 监控和指标

### 缓存监控

```java
@Component
public class CacheMetrics {
    
    @Autowired
    private CacheManager cacheManager;
    
    public CacheStats getCacheStats() {
        Cache cache = cacheManager.getCache("default");
        if (cache instanceof CaffeineCache) {
            com.github.benmanes.caffeine.cache.stats.CacheStats stats = 
                ((CaffeineCache) cache).getNativeCache().stats();
            return new CacheStats(
                stats.hitCount(),
                stats.missCount(),
                stats.loadSuccessCount(),
                stats.loadFailureCount()
            );
        }
        return null;
    }
}
```

### 数据库连接监控

```java
@Component
public class DatabaseMetrics {
    
    @Autowired
    private DataSource dataSource;
    
    public DatabaseInfo getDatabaseInfo() {
        if (dataSource instanceof HikariDataSource) {
            HikariDataSource hikari = (HikariDataSource) dataSource;
            return new DatabaseInfo(
                hikari.getJdbcUrl(),
                hikari.getMaximumPoolSize(),
                hikari.getActiveConnections(),
                hikari.getIdleConnections()
            );
        }
        return null;
    }
}
```

## 测试策略

### 单元测试

```java
@SpringBootTest
@TestPropertySource(properties = "spring.profiles.active=dev-all-in-one")
class DataAccessServiceTest {
    
    @Autowired
    private DataAccessService dataAccessService;
    
    @Test
    void testSaveAndFind() {
        Player player = new Player("test", "测试玩家");
        Player saved = dataAccessService.save(player);
        
        assertNotNull(saved.getId());
        
        Player found = dataAccessService.findById(Player.class, saved.getId())
            .orElseThrow();
        assertEquals("test", found.getName());
    }
}
```

### 集成测试

```java
@SpringBootTest
@ActiveProfiles("dev-all-in-one")
class AllInOneIntegrationTest {
    
    @Autowired
    private AllInOneController controller;
    
    @Test
    void testEnvironmentEndpoint() {
        ResponseEntity<String> response = controller.getEnvironmentInfo();
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().contains("dev-all-in-one"));
    }
}
```

## 部署和运维

### 开发环境部署

```bash
# 使用Docker部署开发环境
docker run -d \
  --name lastwar-dev \
  -p 8080:8080 \
  -v ./data:/app/data \
  -e SPRING_PROFILES_ACTIVE=dev-all-in-one \
  lastwar/all-in-one:latest
```

### 生产环境部署

```bash
# 使用Docker Compose部署生产环境
version: '3.8'
services:
  app:
    image: lastwar/all-in-one:latest
    environment:
      - SPRING_PROFILES_ACTIVE=prod
    depends_on:
      - mysql
      - redis
  
  mysql:
    image: mysql:8.0
    environment:
      - MYSQL_ROOT_PASSWORD=password
      - MYSQL_DATABASE=lastwar
  
  redis:
    image: redis:7.0
```

## 故障处理

### 常见问题解决

#### 数据库文件锁问题
```bash
# 检查SQLite文件锁
fuser ./data/lastwar_dev.db

# 强制解锁（谨慎使用）
rm -f ./data/lastwar_dev.db-wal
rm -f ./data/lastwar_dev.db-shm
```

#### 缓存不一致问题
```java
// 强制刷新缓存
@Component
public class CacheRefreshService {
    
    @Autowired
    private UnifiedCacheService cacheService;
    
    @Scheduled(fixedRate = 300000) // 5分钟刷新一次
    public void refreshCache() {
        cacheService.clear();
        // 重新加载热点数据
    }
}
```

### 性能监控告警

```yaml
# 监控配置
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,cache,db
  endpoint:
    health:
      show-details: always
    cache:
      enabled: true
    db:
      enabled: true
```

## 扩展开发指南

### 添加新的数据源支持

1. 实现DataAccessService接口
2. 创建对应的自动配置类
3. 添加Profile条件注解
4. 更新配置文件模板

### 添加新的缓存支持

1. 实现UnifiedCacheService接口
2. 配置缓存管理器
3. 添加环境切换条件
4. 更新监控指标

### 自定义业务模块

```java
@Component
@Profile("dev-all-in-one")
public class DevGameService implements GameService {
    
    @Autowired
    private DataAccessService dataAccessService;
    
    @Override
    public GameResult processGameLogic(GameRequest request) {
        // 开发环境特定的游戏逻辑实现
        return new GameResult("dev-mode", true);
    }
}
```

通过以上实现细节，All-in-One开发模式提供了完整的开发、测试和部署解决方案，确保了开发效率和生产环境的稳定性。