# All-in-One开发模式快速开始指南

## 概述
All-in-One开发模式允许您在开发阶段只需启动一个Java进程即可调试所有游戏逻辑代码，无需依赖外部MySQL和Redis服务。

## 环境要求
- JDK 8+
- Maven 3.6+
- 无需安装MySQL/Redis

## 快速启动

### 1. 配置开发环境
```bash
# 设置Spring Profile为dev-all-in-one
export SPRING_PROFILES_ACTIVE=dev-all-in-one
```

### 2. 启动单个服务
```bash
# 启动场景服务器（包含所有模块功能）
cd scene-server
mvn spring-boot:run -Dspring.profiles.active=dev-all-in-one
```

### 3. 验证启动状态
访问以下端点验证服务状态：
- 健康检查: `http://localhost:8080/actuator/health`
- 数据源信息: `http://localhost:8080/api/all-in-one/datasource-info`
- 缓存信息: `http://localhost:8080/api/all-in-one/cache-info`

## 功能特性

### 数据存储
- **SQLite数据库**: 文件存储，支持事务操作
- **内存模式**: 可选内存数据库，重启后数据清空
- **持久化模式**: 可选文件持久化，便于调试数据保存

### 缓存系统
- **Caffeine缓存**: 高性能本地缓存
- **TTL支持**: 支持缓存过期时间设置
- **统计信息**: 提供缓存命中率等统计信息

### 调试优势
- **零依赖**: 无需安装外部数据库服务
- **快速启动**: 秒级启动，无需等待数据库连接
- **数据隔离**: 每个开发者独立的数据环境
- **即时重置**: 可快速清空测试数据

## 配置文件说明

### 开发环境配置 (application-dev-all-in-one.yml)
```yaml
spring:
  datasource:
    url: jdbc:sqlite:file:dev_data.db?mode=memory&cache=shared
    driver-class-name: org.sqlite.JDBC
  jpa:
    hibernate:
      ddl-auto: update
    show-sql: true

cache:
  type: caffeine
  caffeine:
    maximum-size: 10000
    expire-after-write: 10m
```

### 生产环境配置 (application-prod.yml)
```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/game_db
    username: root
    password: ${DB_PASSWORD}
  redis:
    host: localhost
    port: 6379

cache:
  type: redis
```

## 切换环境

### 开发环境 → 生产环境
```bash
# 停止开发服务
# 修改配置文件
vim application.yml
# 将spring.profiles.active改为prod
# 重新启动服务
```

### 生产环境 → 开发环境
```bash
# 停止生产服务
# 修改配置文件
vim application.yml
# 将spring.profiles.active改为dev-all-in-one
# 重新启动服务
```

## 常见问题

### Q: 数据如何迁移到生产环境？
A: 使用数据库迁移工具（如Flyway）或导出SQLite数据后导入MySQL。

### Q: 缓存数据如何同步？
A: 开发环境使用本地缓存，生产环境使用Redis集群。缓存策略应设计为可重新生成。

### Q: 性能差异如何？
A: 开发环境性能足够调试使用，生产环境保持高性能MySQL+Redis组合。

## 下一步
- [详细实现指南](./ALL_IN_ONE_IMPLEMENTATION_GUIDE.md)
- [API文档](./API_DOCUMENTATION.md)
- [故障排除](./TROUBLESHOOTING.md)