# All-in-One 开发模式使用指南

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

All-in-One 开发模式是一种专为游戏服务器开发设计的单进程调试环境。通过使用SQLite数据库和Caffeine本地缓存替代MySQL和Redis，开发者可以在无需启动外部数据库服务的情况下，只需启动一个Java进程即可调试所有子模块服务器的游戏逻辑代码。

## 核心特性

### 🔧 统一数据访问层
- **SQLite数据访问**：使用SQLite数据库作为开发环境的数据存储
- **Caffeine缓存服务**：使用高性能本地缓存替代Redis
- **统一接口设计**：提供一致的DataAccessService和UnifiedCacheService接口

### 🚀 环境自动切换
- **Profile机制**：基于Spring Profile实现环境自动切换
- **条件装配**：根据环境自动选择相应的实现类
- **零配置切换**：无需修改代码即可在不同环境间切换

### 🛠 开发友好特性
- **单进程调试**：所有服务器模块集成在单一进程中
- **热重载支持**：支持代码热重载和配置热更新
- **调试工具**：提供丰富的调试接口和监控功能

## 快速开始

### 1. 环境要求

- Java 21+
- Maven 3.8+
- Java 21（无 Spring Boot）

### 2. 启用All-in-One模式

#### 方式一：通过启动参数
```bash
# 启动All-in-One开发模式
mvn spring-boot:run -Dspring-boot.run.profiles=dev-all-in-one

# 或者使用Java命令
java -jar all-in-one-1.0.0-exec.jar --mode=ALL_IN_ONE
```

#### 方式二：通过环境变量
```bash
# 设置环境变量
export SPRING_PROFILES_ACTIVE=dev-all-in-one

# 然后启动应用
mvn spring-boot:run
```

#### 方式三：在IDE中配置
在IDE的运行配置中设置VM参数：
```
--mode=ALL_IN_ONE
```

### 3. 验证配置

启动后访问以下端点验证配置是否正确：

```bash
# 环境信息检查
curl http://localhost:8080/api/all-in-one/environment

# 健康检查
curl http://localhost:8080/api/all-in-one/health

# 管理器信息
curl http://localhost:8080/api/all-in-one/manager-info
```

## 配置文件详解

### application-dev-all-in-one.yml

```yaml
# 数据源配置
spring:
  datasource:
    driver-class-name: org.sqlite.JDBC
    url: jdbc:sqlite:./data/lastwar_dev.db
    
  # JPA配置
  jpa:
    database-platform: org.hibernate.community.dialect.SQLiteDialect
    hibernate:
      ddl-auto: update
      
  # 缓存配置
  cache:
    type: caffeine
    caffeine:
      spec: maximumSize=10000,expireAfterWrite=300s,expireAfterAccess=180s

# 服务器配置
server:
  port: 8080

# 日志配置
logging:
  level:
    com.gzc.just.play.last.war: DEBUG
```

### 自定义配置项

```yaml
all-in-one:
  # 启用模块
  enabled-modules:
    - scene-server
    - gate-server
    - login-server
    - central-server
    - balance-server
    
  # 调试配置
  debug:
    hot-reload: true
    cache-cleanup-interval: 30
    database:
      reset-on-startup: false
      test-data: true
```

## 开发工作流

### 1. 日常开发流程

```bash
# 1. 启动开发环境
mvn spring-boot:run -Dspring-boot.run.profiles=dev-all-in-one

# 2. 编写业务代码
# 3. 自动热重载（无需重启）
# 4. 测试验证
```

### 2. 数据库操作

```java
// 使用统一数据访问接口
@Autowired
private DataAccessService dataAccessService;

// CRUD操作
Player player = new Player("test", "测试玩家");
Player saved = dataAccessService.save(player);
Player found = dataAccessService.findById(Player.class, saved.getId());
```

### 3. 缓存操作

```java
// 使用统一缓存接口
@Autowired
private UnifiedCacheService cacheService;

// 缓存操作
cacheService.put("player:1", player, Duration.ofMinutes(10));
Player cached = cacheService.get("player:1", Player.class);
```

## 环境切换

### 开发环境 -> 生产环境

```bash
# 开发环境（SQLite + Caffeine）
--mode=ALL_IN_ONE

# 生产环境（MySQL + Redis）  
-Dspring.profiles.active=prod
```

### 配置文件自动切换

- `application-dev-all-in-one.yml` - 开发环境配置
- `application-prod.yml` - 生产环境配置
- `application.yml` - 通用配置

## 监控和调试

### 内置监控端点

| 端点 | 功能 | 访问方式 |
|-----|------|----------|
| `/api/all-in-one/environment` | 环境信息 | GET |
| `/api/all-in-one/health` | 健康检查 | GET |
| `/api/all-in-one/manager-info` | 管理器信息 | GET |

### 日志监控

```yaml
logging:
  level:
    # 启用SQL日志
    org.hibernate.SQL: DEBUG
    # 启用参数绑定日志
    org.hibernate.type.descriptor.sql.BasicBinder: TRACE
    # 启用缓存操作日志
    com.gzc.just.play.last.war.common.share.cache: DEBUG
```

## 性能优化

### SQLite优化配置

```yaml
spring:
  jpa:
    properties:
      hibernate:
        # 启用WAL模式
        connection.journal_mode: WAL
        # 批量操作优化
        jdbc.batch_size: 20
        order_inserts: true
        order_updates: true
```

### Caffeine缓存优化

```yaml
caffeine:
  # 根据内存情况调整
  maximum-size: 10000
  # 根据业务需求调整过期时间
  expire-after-write: 300
  expire-after-access: 180
```

## 故障排除

### 常见问题

1. **数据库连接失败**
   - 检查SQLite数据库文件路径
   - 确保data目录有写入权限

2. **缓存不生效**
   - 检查Caffeine配置是否正确
   - 验证缓存键的序列化/反序列化

3. **Profile不生效**
   - 检查启动参数是否正确
   - 验证配置文件命名规范

### 调试技巧

```java
// 启用详细日志
@Autowired
private Environment environment;

public void debugEnvironment() {
    System.out.println("Active Profiles: " + 
        String.join(", ", environment.getActiveProfiles()));
    System.out.println("Database Type: " + 
        environment.getProperty("all-in-one.database.type"));
}
```

## 最佳实践

### 代码编写

1. **始终使用接口**：通过DataAccessService和UnifiedCacheService接口访问数据
2. **避免硬编码**：使用配置项而非硬编码值
3. **合理使用缓存**：根据业务场景选择合适的缓存策略

### 配置管理

1. **环境分离**：开发、测试、生产环境配置完全分离
2. **敏感信息保护**：生产环境密码等敏感信息使用环境变量
3. **版本控制**：配置文件纳入版本控制，但排除敏感信息

## 扩展开发

### 自定义数据源

如需支持其他数据库，实现DataAccessService接口：

```java
@Component
@Profile("custom-db")
public class CustomDataAccessService implements DataAccessService {
    // 实现接口方法
}
```

### 自定义缓存

如需支持其他缓存，实现UnifiedCacheService接口：

```java
@Component  
@Profile("custom-cache")
public class CustomCacheService implements UnifiedCacheService {
    // 实现接口方法
}
```

## 总结

All-in-One开发模式为游戏服务器开发提供了极大的便利，通过统一的抽象层和自动环境切换机制，开发者可以专注于业务逻辑开发，而无需关心底层基础设施的差异。这种模式特别适合快速迭代开发和团队协作场景。