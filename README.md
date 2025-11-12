# Last War Java Server

这是基于Java实现的Last War游戏服务器，包括SceneServer（场景服务器）、GateServer（网关服务器）和TestClient（测试客户端）。

## 模块结构

- **common**: 公共模块，包含消息协议、网络编解码器等公共组件
- **scene-server**: 场景服务器，实现游戏核心逻辑
- **gate-server**: 网关服务器，处理客户端连接和消息路由
- **test-client**: 测试客户端，模拟Unity客户端发送各种游戏操作消息

## 快速开始

### 1. 编译项目

在项目根目录执行：

```bash
mvn clean install
```

### 2. 启动服务器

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

# SceneServer连接配置
scene.server.host=127.0.0.1
scene.server.port=50001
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

### GateServer

- 管理客户端连接
- 消息路由和转发
- 用户认证
- 会话管理
- 心跳检测
- 连接和管理SceneServer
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

1. 启动SceneServer
2. 启动GateServer
3. GateServer会自动连接到SceneServer
4. 启动TestClient
5. TestClient会自动连接到GateServer
6. 发送登录消息
7. 进入战斗
8. 选择英雄
9. 模拟各种游戏操作
10. GateServer将游戏操作消息转发到SceneServer
11. SceneServer处理消息并返回响应

## 下一步计划

1. 实现更完整的游戏逻辑
2. 添加更多测试场景
3. 实现LoginServer
4. 实现CentralServer
5. 实现BalanceServer

## 技术栈

- Java 21
- Spring Boot 3.2.0
- Netty 4.1.100
- Maven
- Lombok