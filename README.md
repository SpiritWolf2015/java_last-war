# Last War Java Server

这是基于Java实现的Last War游戏服务器，包括LoginServer（登录服务器）、SceneServer（场景服务器）、GateServer（网关服务器）和TestClient（测试客户端）。

## 模块结构

- **common**: 公共模块，包含消息协议、网络编解码器等公共组件
- **login-server**: 登录服务器，处理用户认证和会话管理
- **scene-server**: 场景服务器，实现游戏核心逻辑
- **gate-server**: 网关服务器，处理客户端连接和消息路由
- **robot-client**: 机器人客户端，模拟Unity客户端发送各种游戏操作消息
- **all-in-one**: 包含所有服务器子模块、机器人客户端子模块，用于开发阶段只需要启动一个Java进程就可以调试所有子模块逻辑，使用SQLite+Caffeine替代MySQL+Redis

## 快速开始

### 1. 编译项目

在项目根目录执行：

```bash
# 执行 mvn clean install -DskipTests 重新构建整个项目，-DskipTests 表示跳过单元测试
mvn clean install -DskipTests
```

### 2. 启动服务器

#### 启动登录服务器

```bash
# Windows (完整版)
start-login-server.bat

# Windows (简化版，推荐)
start-login-server-simple.bat

# Linux/Mac
cd login-server && mvn spring-boot:run
```

简化版LoginServer提供了一个基本的HTTP API，可以通过以下URL测试：
- 状态检查: http://localhost:8080/api/login/status
- 用户认证: POST http://localhost:8080/api/login/authenticate

#### 启动场景服务器

```bash
# Windows
start-scene-server.bat

# Linux/Mac
cd scene-server && mvn spring-boot:run
```

#### 启动网关服务器

```bash
# Windows
start-gate-server.bat

# Linux/Mac
cd gate-server && mvn spring-boot:run
```

### 3. 启动测试客户端

```bash
# Windows
start-test-client.bat

# Linux/Mac
cd test-client && mvn spring-boot:run
```

### 4. 启动all-in-one

```bash
java -jar all-in-one/target/all-in-one-1.0.0.jar
```

## 配置说明

### GateServer配置

文件位置: `gate-server/src/main/resources/application.properties`

```properties
# GateServer Web服务端口
server.port=8082

# GateServer Netty服务端口（客户端连接端口）
gate.server.port=40001
gate.server.boss-threads=1
gate.server.worker-threads=4
gate.server.idle-time=300

# GateServer ID和密码（用于SceneServer认证）
gate.server.id=1
gate.server.password=test_password

# 服务发现（强制 Nacos）
# GateServer 连接 SceneServer / CentralServer / LoginServer 均通过 Nacos 服务发现完成，无需配置对端 host/port
# 如需调整 Nacos 地址/命名空间，请参考 docs/nacos/NACOS_INTEGRATION.md
```

### LoginServer配置

文件位置: `login-server/src/main/resources/application.properties`

```properties
# LoginServer Web服务端口
server.port=8080

# LoginServer Netty服务端口（GateServer连接端口）
login.server.port=30001
login.server.boss-threads=1
login.server.worker-threads=4
login.server.idle-time=300

# LoginServer ID和密码（用于SDK认证）
login.server.id=1
login.server.password=login_password

# SDK连接配置
sdk.server.host=127.0.0.1
sdk.server.port=9001

# GateServer连接配置
gate.server.host=127.0.0.1
gate.server.port=40001
gate.server.id=1
gate.server.password=test_password

# 会话配置
session.timeout=1800
session.cleanup.interval=60

# 用户认证配置
auth.token.expire=3600
auth.token.secret=last_war_token_secret
auth.max.retry=5
auth.lock.time=300

# 日志级别
logging.level.com.lastwar=INFO
logging.level.io.netty=WARN
```

### SceneServer配置

文件位置: `scene-server/src/main/resources/application.properties`

```properties
# SceneServer Web服务端口
server.port=8081

# SceneServer Netty服务端口（GateServer连接端口）
scene.server.port=50001
scene.server.boss-threads=1
scene.server.worker-threads=4
scene.server.password=test_password
```

### TestClient配置

文件位置: `test-client/src/main/resources/application.properties`

```properties
# TestClient Web服务端口
server.port=8083

# GateServer连接配置
gate.server.host=127.0.0.1
gate.server.port=40001
```

## 功能说明

### LoginServer

- 用户认证和登录
- 会令牌生成和管理
- 会话验证
- 用户账户安全（登录失败锁定）
- GateServer注册和管理
- 心跳检测

### GateServer

- 管理客户端连接
- 消息路由和转发
- 用户认证（通过LoginServer）
- 会话管理
- 心跳检测
- 连接和管理SceneServer
- 连接和管理LoginServer
- 转发客户端消息到SceneServer
- 转发SceneServer消息到客户端

### SceneServer

- 战斗逻辑
- 游戏对象管理
- 技能系统
- Buff系统
- 野怪出生管理
- 处理来自GateServer的消息
- 向GateServer发送响应消息

### TestClient

- 模拟客户端连接
- 发送各种游戏操作消息
- 模拟英雄移动、技能使用、攻击等操作
- 自动测试场景

## 测试流程

1. 启动LoginServer
2. 启动SceneServer
3. 启动GateServer
4. GateServer会自动连接到LoginServer和SceneServer
5. 启动TestClient
6. TestClient会自动连接到GateServer
7. 发送登录消息到GateServer
8. GateServer转发登录消息到LoginServer
9. LoginServer验证用户并返回登录结果
10. 登录成功后，进入战斗
11. 选择英雄
12. 模拟各种游戏操作
13. GateServer将游戏操作消息转发到SceneServer
14. SceneServer处理消息并返回响应

## 下一步计划

1. 实现更完整的游戏逻辑
2. 添加更多测试场景

## 已完成模块

1. ✅ LoginServer：用户认证、会话管理、JWT令牌生成
2. ✅ GateServer：客户端连接管理、消息路由
3. ✅ SceneServer：游戏核心逻辑、战斗系统
4. ✅ CentralServer：服务器协调、数据同步
5. ✅ BalanceServer：负载均衡、服务器分配
6. ✅ TestClient：模拟客户端测试

## 测试

### 单元测试

每个模块都包含全面的单元测试：

- **LoginServer**: 测试JWT令牌管理和认证功能
- **CentralServer**: 测试服务器注册和状态更新
- **BalanceServer**: 测试负载均衡算法
- **Common模块**: 测试消息序列化和反序列化

### 集成测试

集成测试位于`integration-test`模块，测试各个服务器之间的交互：

```bash
# 运行集成测试
run-integration-tests.bat
```

## 技术栈

- Java 21
- Spring Boot 3.2.0
- Netty 4.1.100
- Maven
- Lombok
- JWT (JSON Web Token)
- Jackson