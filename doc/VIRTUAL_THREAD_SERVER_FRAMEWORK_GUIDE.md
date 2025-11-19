# 虚拟线程服务器框架使用指南

## 概述

本文档介绍了虚拟线程服务器框架的设计与使用方法。该框架为各个服务器（login-server, balance-server, central-server, scene-server）提供了统一的虚拟线程处理方式，简化了服务器开发并提高了性能。

## 框架架构

### 核心组件

1. **VirtualThreadServerFramework** - 虚拟线程服务器框架的核心类
   - 管理服务器会话
   - 管理消息处理器
   - 提供统一的消息提交接口

2. **MessageHandlerManager** - 消息处理器管理器
   - 管理消息处理器的注册和获取
   - 提供消息ID到消息名称的映射
   - 根据服务器类型初始化不同的消息名称

3. **ServerSession** - 服务器会话类
   - 封装一个连接的消息处理逻辑
   - 每个会话对应一个虚拟线程
   - 提供消息队列和处理循环

4. **VirtualThreadNettyServer** - 虚拟线程Netty服务器基类
   - 提供统一的Netty服务器实现
   - 支持虚拟线程处理
   - 各个具体服务器可以继承此类

### 设计模式

1. **模板方法模式** - VirtualThreadNettyServer定义了服务器启动和消息处理的基本流程，子类可以重写特定方法
2. **策略模式** - 不同类型的服务器可以实现不同的处理策略
3. **工厂模式** - MessageHandlerManager根据消息ID创建对应的消息处理器
4. **观察者模式** - 会话状态变化通知框架

## 使用方法

### 1. 创建服务器实现

继承`VirtualThreadNettyServer`类，实现抽象方法：

```java
@Component
public class LoginNettyServer extends VirtualThreadNettyServer {
    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.LOGIN_SERVER;
    }
    
    @Override
    protected void initializeHandlers() {
        // 注册消息处理器
        framework.registerHandler(new LoginMessageHandler());
        framework.registerHandler(new LogoutMessageHandler());
        // ...
    }
    
    // 可选：重写连接事件处理方法
    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // 自定义连接建立处理
    }
}
```

### 2. 创建消息处理器

实现`SimpleMessageHandler`接口：

```java
@Component
public class LoginMessageHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(LoginMessageHandler.class);
    
    private static final int LOGIN_REQUEST = 1;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 处理消息
        if (!(message instanceof Login)) {
            logger.error("Received invalid message type: {}", message.getClass().getName());
            return;
        }
        
        Login loginRequest = (Login) message;
        // 实现具体的业务逻辑
    }
    
    @Override
    public int getMessageId() {
        return LOGIN_REQUEST;
    }
    
    @Override
    public String getName() {
        return "LoginMessageHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        return new ProtobufDeserializer<>(Login.class, LOGIN_REQUEST, bytes -> {
            try {
                return Login.parseFrom(bytes);
            } catch (Exception e) {
                logger.error("Failed to deserialize Login message", e);
                return null;
            }
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}
```

### 3. 配置应用启动类

使用`@Import`注解导入处理器和服务器类：

```java
@SpringBootApplication
@Import({
    LoginMessageHandler.class,
    LogoutMessageHandler.class,
    LoginNettyServer.class
})
public class LoginServerApplicationRefactored {
    private static final Logger log = LoggerFactory.getLogger(LoginServerApplicationRefactored.class);

    public static void main(String[] args) {
        log.info("Starting LoginServer Application with Virtual Thread Framework...");
        SpringApplication.run(LoginServerApplicationRefactored.class, args);
    }
}
```

## 虚拟线程优势

1. **轻量级** - 虚拟线程比传统线程更轻量，可以创建更多线程
2. **简化编程模型** - 每个连接对应一个虚拟线程，避免了复杂的线程池管理
3. **避免阻塞** - 虚拟线程在阻塞时会被挂起，释放底层线程资源
4. **高并发** - 可以处理更多的并发连接，提高服务器吞吐量
5. **简化调试** - 每个连接的消息处理在同一个线程中，便于调试

## 配置参数

服务器可以通过配置文件配置以下参数：

```properties
# 服务器端口
server.port=8080

# Boss线程数
server.boss-threads=1

# Worker线程数
server.worker-threads=4

# 空闲时间（秒）
server.idle-time=300
```

## 性能调优

1. **调整线程数** - 根据服务器负载调整worker-threads参数
2. **优化缓冲区** - 调整SO_RCVBUF和SO_SNDBUF参数
3. **消息处理优化** - 在消息处理器中避免长时间阻塞操作
4. **会话管理** - 及时清理不活跃的会话

## 监控和日志

框架提供了详细的日志记录：

1. 连接建立和关闭
2. 消息接收和处理
3. 错误和异常
4. 性能统计

可以通过日志级别调整输出详细程度。

## 示例

完整的使用示例可以参考以下文件：

1. `LoginNettyServer` - 登录服务器实现
2. `LoginMessageHandler` - 登录消息处理器实现
3. `LoginServerApplicationRefactored` - 登录服务器启动类

## 迁移指南

要将现有服务器迁移到虚拟线程框架，请按以下步骤操作：

1. 创建继承自`VirtualThreadNettyServer`的服务器类
2. 将现有消息处理器重构为实现`SimpleMessageHandler`接口
3. 更新应用启动类，导入新的处理器和服务器类
4. 测试并调优

## 注意事项

1. 虚拟线程需要JDK 21或更高版本
2. 确保消息处理器中的操作不会长时间阻塞虚拟线程
3. 避免在消息处理器中创建不必要的同步
4. 及时释放资源，避免内存泄漏

## 总结

虚拟线程服务器框架为游戏服务器提供了统一的处理模式，简化了开发并提高了性能。通过使用虚拟线程，我们可以更高效地处理大量并发连接，同时保持代码的简洁和可维护性。