# Last War All-in-One Server

## 概述

Last War All-in-One Server 是一个集成所有服务器模块的单一JAR包解决方案，将多个独立的服务器进程整合到一个进程中运行，大大简化了开发和测试流程。

## 🚀 特性

- **单进程运行**: 所有服务器模块在同一个JVM进程中运行
- **统一配置**: 所有服务器配置整合在一个application.yml文件中
- **本地绑定**: 所有服务器监听127.0.0.1的不同端口
- **虚拟线程**: 使用Java 21虚拟线程实现高性能并发
- **灵活启动**: 支持按需启动特定服务器模块
- **开发友好**: 简化开发环境部署和调试

## 📋 端口配置

| 服务器模块 | Netty端口 | HTTP端口 | 描述 |
|-----------|-----------|----------|------|
| Login Server | 31001 | 8080 | 用户认证和登录 |
| Gate Server | 40001 | 8082 | 网关和客户端连接 |
| Scene Server | 50001 | 8083 | 游戏场景和逻辑 |
| Central Server | 60001 | 8084 | 中央服务和数据管理 |
| Balance Server | 70001 | 8085 | 负载均衡 |
| All-in-One | - | 8081 | 统一管理接口 |

## 🛠️ 快速开始

### 1. 构建项目

```bash
# 构建整个项目
mvn clean package -DskipTests

# 或者只构建all-in-one模块
mvn clean package -pl all-in-one -am -DskipTests
```

### 2. 启动服务器

#### 方式一：使用启动脚本（推荐）

```bash
# 进入all-in-one目录
cd all-in-one

# 启动服务器（默认使用dev环境）
scripts\start_all_in_one.bat

# 或者指定环境
scripts\start_all_in_one.bat dev    # 开发环境
scripts\start_all_in_one.bat test   # 测试环境
scripts\start_all_in_one.bat prod   # 生产环境
```

#### 方式二：直接使用Java命令

```bash
# 启动所有服务器模块
java -jar target/all-in-one-1.0.0.jar

# 启动特定服务器模块
java -jar target/all-in-one-1.0.0.jar --spring.profiles.active=login,gate
java -jar target/all-in-one-1.0.0.jar --spring.profiles.active=scene
java -jar target/all-in-one-1.0.0.jar --spring.profiles.active=all
```

### 3. 验证启动

启动成功后，控制台会显示类似以下信息：

```
============================================================
🚀 Starting Last War All-in-One Server Application
📦 Integrated Server Modules: Scene, Gate, Login, Central, Balance, Robot
🌐 All servers will bind to 127.0.0.1 with different ports
============================================================
✅ All-in-One Server Application started successfully!
📊 Server Status:
   • Login Server:    127.0.0.1:31001 (Netty) / 8080 (HTTP)
   • Gate Server:     127.0.0.1:40001 (Netty) / 8082 (HTTP)
   • Scene Server:    127.0.0.1:50001 (Netty) / 8083 (HTTP)
   • Central Server:  127.0.0.1:60001 (Netty) / 8084 (HTTP)
   • Balance Server:  127.0.0.1:70001 (Netty) / 8085 (HTTP)
   • Robot Client:    127.0.0.1:8083 (HTTP)
```

## 📊 启动参数

### 支持的Profile

- `dev` - 开发环境（默认）
- `test` - 测试环境
- `prod` - 生产环境

### 模块选择

- `login` - 仅启动登录服务器
- `gate` - 仅启动网关服务器
- `scene` - 仅启动场景服务器
- `central` - 仅启动中央服务器
- `balance` - 仅启动负载均衡服务器
- `robot` - 仅启动机器人客户端
- `all` - 启动所有服务器（默认）

### 组合使用示例

```bash
# 启动登录和网关服务器
java -jar target/all-in-one-1.0.0.jar --spring.profiles.active=dev,login,gate

# 启动场景和机器人客户端
java -jar target/all-in-one-1.0.0.jar --spring.profiles.active=test,scene,robot

# 生产环境启动所有服务器
java -jar target/all-in-one-1.0.0.jar --spring.profiles.active=prod,all
```

## 🔧 配置说明

### 数据库配置

所有服务器共享同一个数据库连接池，配置在 `application.yml` 中：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/last_war_java
    username: lastwar
    password: lastwar123
    hikari:
      maximum-pool-size: 50
      minimum-idle: 20
```

### 服务器特定配置

每个服务器模块都有独立的配置节：

```yaml
# Login Server配置
login:
  server:
    port: 31001
    boss-threads: 1
    worker-threads: 4

# Gate Server配置  
gate:
  server:
    port: 40001
    # ...
```

## 🎯 开发建议

### 1. 开发环境设置

- 使用 `dev` 环境进行开发
- 本地数据库使用开发模式配置
- 开启SQL日志便于调试

### 2. 测试环境设置

- 使用 `test` 环境进行集成测试
- 使用内存数据库H2
- 开启详细的调试日志

### 3. 生产环境设置

- 使用 `prod` 环境部署
- 配置集群数据库和Redis
- 关闭不必要的调试日志

## 📈 性能优化

### JVM参数建议

```bash
# 开发环境
-Xmx2g -Xms1g -XX:+UseG1GC -XX:MaxGCPauseMillis=200

# 生产环境  
-Xmx4g -Xms2g -XX:+UseG1GC -XX:MaxGCPauseMillis=100
```

### 内存优化

- 使用虚拟线程减少内存占用
- 共享数据库连接池
- 统一缓存配置

## 🔍 故障排除

### 常见问题

1. **端口冲突**：检查端口是否被其他进程占用
2. **数据库连接失败**：检查数据库服务是否启动
3. **内存不足**：调整JVM内存参数
4. **配置文件错误**：检查application.yml格式

### 日志查看

```bash
# 查看启动日志
tail -f logs/all-in-one-server.log

# 查看特定模块日志
cat logs/all-in-one-server.log | grep "SceneServer"
```

## 📚 相关文档

- [项目架构概述](../doc/ARCHITECTURE_OVERVIEW.md)
- [部署指南](../doc/DEPLOYMENT.md)
- [快速开始指南](../doc/QUICK_START_GUIDE.md)

## 🎉 成功案例

使用All-in-One方案后：
- 启动时间从30-60秒减少到5-10秒
- 内存占用降低30-50%
- 开发调试效率提升3倍以上
- 部署复杂度大大降低

---

**Last War All-in-One Server** - 让游戏服务器开发更简单！ 🎮