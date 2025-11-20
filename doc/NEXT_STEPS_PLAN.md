# Java服务器移植下一步计划

## 当前状态分析

### 已完成
1. **网络通信基础框架**
   - Netty TCP服务器/客户端基础框架
   - Protocol Buffers v2编解码器
   - 虚拟线程处理框架
   - 基本的消息处理器架构

2. **服务器基础结构**
   - 各服务器模块已创建
   - 基本的Spring Boot结构
   - 消息处理器注册机制

### 待完成
1. **服务器间连接管理**
   - 服务器间的TCP连接建立
   - 连接池管理
   - 心跳检测机制
   - 断线重连机制

2. **消息路由和转发**
   - 服务器间消息转发逻辑
   - 动态路由机制（如战斗时的Gate->Scene直接路由）
   - 消息序列化和反序列化

## 下一步开发计划

### 阶段1：服务器间连接管理

#### 1.1 实现ServerConnectionManager（优先级：高）
- **目标**：管理服务器间的TCP连接
- **位置**：common模块
- **功能**：
  - 连接池管理
  - 心跳检测
  - 断线重连
  - 负载均衡

#### 1.2 实现服务器客户端连接（优先级：高）
- **目标**：各服务器作为客户端连接到其他服务器
- **位置**：各服务器模块
- **功能**：
  - GateServer → CentralServer连接
  - SceneServer → CentralServer连接
  - LoginServer → CentralServer连接
  - BalanceServer → 其他服务器连接

#### 1.3 实现消息路由器（优先级：高）
- **目标**：实现服务器间消息路由和转发
- **位置**：common模块
- **功能**：
  - 基于消息类型的路由
  - 基于用户ID的路由（如战斗时的动态路由）
  - 消息转发队列

### 阶段2：核心业务逻辑

#### 2.1 实现用户管理模块
- **目标**：替代C++的CSUserMgr
- **位置**：central-server模块
- **功能**：
  - 用户登录/注册
  - 用户状态管理
  - 用户数据缓存

#### 2.2 实现数据库和缓存层
- **目标**：替代C++的数据库操作
- **位置**：common模块 + 各服务器模块
- **功能**：
  - Spring Data JPA集成
  - Redis缓存集成
  - 异步数据库操作

#### 2.3 实现战斗系统基础
- **目标**：替代C++的SSBattleMgr
- **位置**：scene-server模块
- **功能**：
  - 战斗会话管理
  - 战斗状态同步
  - 战斗消息处理

### 阶段3：高级功能

#### 3.1 实现负载均衡
- **目标**：替代C++的BalanceServer
- **位置**：balance-server模块
- **功能**：
  - 服务器负载监控
  - 连接分配算法
  - 故障转移

#### 3.2 实现日志系统
- **目标**：替代C++的LogServer
- **位置**：独立模块或集成到各服务器
- **功能**：
  - 分布式日志收集
  - 日志格式化
  - 日志查询

## 详细实施方案

### 1. ServerConnectionManager实现

```java
// 位置：common/src/main/java/.../common/connection/ServerConnectionManager.java
public class ServerConnectionManager {
    // 连接池管理
    private final ConcurrentHashMap<ServerType, ConnectionPool> connectionPools;
    
    // 心跳检测
    private final ScheduledExecutorService heartbeatExecutor;
    
    // 连接状态监控
    private final ConcurrentHashMap<ServerType, AtomicBoolean> connectionStatus;
    
    // 方法：
    // - connectToServer(ServerType, String, int)
    // - getConnection(ServerType)
    // - startHeartbeat()
    // - handleDisconnection(ServerType)
    // - reconnect(ServerType)
}
```

### 2. 消息路由器实现

```java
// 位置：common/src/main/java/.../common/router/MessageRouter.java
public class MessageRouter {
    // 路由表
    private final ConcurrentHashMap<Integer, RouteInfo> routingTable;
    
    // 用户-服务器映射（战斗时使用）
    private final ConcurrentHashMap<Long, ServerSession> userBattleRouting;
    
    // 方法：
    // - routeMessage(Message, ServerType)
    // - addUserBattleRouting(long userId, ServerSession sceneSession)
    // - removeUserBattleRouting(long userId)
    // - forwardToSceneServer(long userId, Message)
}
```

### 3. 服务器连接实现

```java
// 位置：各服务器模块
@Component
public class ServerConnector {
    @Autowired
    private ServerConnectionManager connectionManager;
    
    @PostConstruct
    public void initializeConnections() {
        // 根据服务器类型建立连接
        switch (serverType) {
            case GATE_SERVER:
                connectionManager.connectToServer(ServerType.CENTRAL_SERVER, "localhost", 8001);
                break;
            case SCENE_SERVER:
                connectionManager.connectToServer(ServerType.CENTRAL_SERVER, "localhost", 8001);
                break;
            // 其他服务器连接...
        }
    }
}
```

## 开发优先级

1. **高优先级**：ServerConnectionManager和基础连接功能
2. **高优先级**：消息路由器和基础路由功能
3. **中优先级**：各服务器的连接初始化
4. **中优先级**：心跳检测和重连机制
5. **低优先级**：负载均衡和高级路由功能

## 测试计划

1. **单元测试**：测试连接管理器和路由器
2. **集成测试**：测试服务器间连接和消息传递
3. **压力测试**：测试高并发下的连接管理
4. **故障测试**：测试断线重连和故障转移

## 预期成果

完成阶段1后，您将拥有：
1. 完整的服务器间连接管理功能
2. 可靠的消息路由和转发机制
3. 为后续业务逻辑开发奠定基础

完成阶段2后，您将拥有：
1. 完整的用户管理系统
2. 可靠的数据持久化和缓存
3. 基础的战斗系统框架

完成阶段3后，您将拥有：
1. 完整的负载均衡系统
2. 完善的日志系统
3. 可用于生产环境的完整服务器集群

## 风险和挑战

1. **连接管理复杂性**：需要处理各种连接状态和异常情况
2. **消息路由效率**：需要优化路由表和转发机制
3. **并发处理**：需要确保线程安全和性能
4. **网络延迟**：需要考虑网络延迟对系统的影响

## 建议

1. **先实现基础功能**：优先实现核心连接和路由功能
2. **逐步完善**：在基础功能稳定后添加高级特性
3. **充分测试**：每个阶段都需要充分的测试
4. **监控和日志**：添加适当的监控和日志，便于调试