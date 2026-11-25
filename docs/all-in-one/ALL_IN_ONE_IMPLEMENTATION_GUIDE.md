# Java游戏服务器All-in-One开发模式实现指南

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


## 概述

本指南详细介绍了如何实现Java游戏服务器的All-in-One开发模式，该模式通过在开发阶段使用SQLite代替MySQL、Caffeine代替Redis，实现只需启动一个Java进程即可调试所有游戏逻辑代码的目标。

## 架构设计

### 核心架构图

```mermaid
graph TB
    A[业务逻辑层] --> B[统一数据访问层]
    B --> C[数据访问适配器]
    B --> D[缓存适配器]
    
    C --> E[SQLite适配器]
    C --> F[MySQL适配器]
    
    D --> G[Caffeine适配器]
    D --> H[Redis适配器]
    
    I[配置文件] --> J[环境切换器]
    J --> K[开发环境: SQLite+Caffeine]
    J --> L[生产环境: MySQL+Redis]
```

### 核心组件

1. **统一数据访问层接口** (`DataAccessService`)
2. **统一缓存服务接口** (`UnifiedCacheService`)
3. **环境检测与配置管理**
4. **自动装配与条件配置**

## 实现步骤

### 第一阶段：统一接口设计

#### 1. 数据访问抽象接口

创建`DataAccessService`接口，提供统一的数据访问方法：

```java
public interface DataAccessService {
    <T, ID> Optional<T> findById(Class<T> entityClass, ID id);
    <T> T save(T entity);
    <T> void delete(T entity);
    // ... 其他CRUD操作
}
```

#### 2. 缓存抽象接口

创建`UnifiedCacheService`接口，提供统一的缓存操作：

```java
public interface UnifiedCacheService {
    <T> T get(String key, Class<T> clazz);
    void set(String key, Object value);
    void delete(String key);
    // ... 其他缓存操作
}
```

### 第二阶段：适配器实现

#### 1. SQLite数据访问实现

实现`SQLiteDataAccessService`，基于JPA/Hibernate：

```java
@Service
@Profile("dev-all-in-one")
public class SQLiteDataAccessService implements DataAccessService {
    // SQLite具体实现
}
```

#### 2. Caffeine缓存实现

实现`CaffeineCacheService`，提供高性能本地缓存：

```java
@Service
@Profile("dev-all-in-one")
public class CaffeineCacheService implements UnifiedCacheService {
    // Caffeine具体实现
}
```

### 第三阶段：配置管理

#### 1. 开发环境配置

创建`application-dev-all-in-one.yml`：

```yaml
spring:
  datasource:
    driver-class-name: org.sqlite.JDBC
    url: jdbc:sqlite:./data/lastwar_dev.db
  cache:
    type: caffeine
```

#### 2. 生产环境配置

创建`application-prod.yml`：

```yaml
spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://localhost:3306/lastwar_prod
  cache:
    type: redis
```

### 第四阶段：条件装配

#### 1. 自动配置类

创建`AutoConfiguration`，根据环境自动装配组件：

```java
@Configuration
@ConditionalOnProperty(name = "spring.profiles.active", havingValue = "dev-all-in-one")
public class SQLiteAutoConfiguration {
    // SQLite相关Bean配置
}
```

#### 2. 环境检测器

创建`EnvironmentDetector`，提供环境检测功能：

```java
@Component
public class EnvironmentDetector {
    public boolean isDevelopment() { /* ... */ }
    public boolean isProduction() { /* ... */ }
}
```

## 使用方法

### 1. 启用开发环境

在启动参数中指定Profile：

```bash
java -jar your-app.jar --mode=ALL_IN_ONE
```

### 2. 业务代码使用

在业务代码中注入统一服务：

```java
@Service
public class GameService {
    
    @Autowired
    private DataAccessManager dataAccessManager;
    
    public void processGameLogic() {
        // 使用统一的数据访问服务
        DataAccessService dataAccess = dataAccessManager.getDataAccessService();
        
        // 使用统一的缓存服务
        UnifiedCacheService cache = dataAccessManager.getCacheService();
        
        // 业务逻辑...
    }
}
```

### 3. 环境切换

切换环境只需修改启动参数：

- **开发环境**: `--mode=ALL_IN_ONE`
- **生产环境**: `--mode=CLUSTER`

## 技术细节

### SQLite配置优化

```yaml
sqlite:
  database:
    path: ./data/lastwar_dev.db
  connection:
    foreign_keys: true
    journal_mode: WAL
    synchronous: NORMAL
```

### Caffeine缓存配置

```yaml
caffeine:
  maximum-size: 10000
  expire-after-write: 300s
  expire-after-access: 180s
  record-stats: true
```

### 事务管理

```java
@Transactional
public void businessMethod() {
    // 事务操作会自动适配到当前环境的数据库
    dataAccessService.save(entity);
    cacheService.set(cacheKey, entity);
}
```

## 性能考虑

### 开发环境性能

- **SQLite**: 文件数据库，适合单机开发
- **Caffeine**: 内存缓存，高性能
- **零外部依赖**: 无需安装MySQL/Redis

### 生产环境性能

- **MySQL**: 企业级关系数据库
- **Redis**: 分布式缓存
- **集群支持**: 支持水平扩展

## 测试策略

### 单元测试

```java
@SpringBootTest
@ActiveProfiles("dev-all-in-one")
public class AllInOneIntegrationTest {
    // 测试开发环境下的组件
}
```

### 集成测试

```java
@SpringBootTest
@ActiveProfiles("prod")
public class ProductionIntegrationTest {
    // 测试生产环境下的组件
}
```

## 部署指南

### 开发环境部署

1. 确保Java 17+环境
2. 无需安装MySQL/Redis
3. 直接运行：`java -jar app.jar --mode=ALL_IN_ONE`

### 生产环境部署

1. 安装MySQL和Redis
2. 配置数据库连接
3. 运行：`java -jar app.jar --mode=CLUSTER`

## 监控与调试

### 健康检查接口

```
GET /api/all-in-one/health
```

### 环境信息接口

```
GET /api/all-in-one/environment
```

## 常见问题

### Q: 如何切换环境？
A: 修改`spring.profiles.active`参数即可

### Q: 开发环境需要哪些依赖？
A: 只需要SQLite JDBC驱动和Caffeine库

### Q: 生产环境如何配置？
A: 需要配置MySQL和Redis连接信息

### Q: 是否支持热切换？
A: 不支持运行时热切换，需要重启应用

## 总结

All-in-One开发模式通过统一抽象层和条件装配，实现了开发环境与生产环境的无缝切换。该方案显著提升了开发效率，降低了环境依赖，同时保持了生产环境的性能和可靠性。