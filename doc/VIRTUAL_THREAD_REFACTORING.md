# JDK21虚拟线程重构

## 概述

根据用户反馈，原有的虚拟线程使用方式存在问题，基本上是将虚拟线程当作传统线程池来使用，没有充分发挥JDK21虚拟线程"一个任务一个线程"的轻量级特性。

本次重构的目标是将设计更符合虚拟线程的理念，采用"一个独立业务实体对应一个虚拟线程"的模式，类似于Go语言的协程使用方式。

## 原有设计的问题

1. **固定线程池大小**：`new ThreadedMessageRouter(messageSerializer, 8)` 使用固定数量的虚拟线程，与传统线程池没有本质区别
2. **队列阻塞模式**：使用`BlockingQueue`等待任务分配，导致消息需要排队等待处理
3. **不符合虚拟线程设计理念**：虚拟线程设计初衷是为每个独立任务创建一个线程，而不是重用线程

## 新的设计理念

1. **GateServer**：为每个客户端网络连接创建一个虚拟线程，在该虚拟线程中使用死循环不断接收网络消息进行处理
2. **SceneServer**：为每个战斗新建一个虚拟线程，在该虚拟线程中使用死循环处理这个战斗里面所有玩家的战斗游戏业务逻辑
3. **独立业务实体对应一个虚拟线程**：一个连接、一个战斗等都对应一个独立的虚拟线程

## 重构内容

### 1. GateServer虚拟线程设计

#### VirtualThreadPerClientHandler类
- 为每个客户端连接创建一个专用的虚拟线程
- 使用`ClientSession`封装客户端会话的处理逻辑
- 每个客户端会话有自己的消息队列和处理线程

#### ClientSession类
- 封装一个客户端连接的消息处理逻辑
- 使用`ConcurrentLinkedQueue`作为消息队列
- 在专用虚拟线程中处理消息，实现"一个连接一个线程"

#### ClientConnectionHandler重构
- 替换原来的`ThreadedMessageRouter`为`VirtualThreadPerClientHandler`
- 在`channelActive`时为客户端创建并启动专用虚拟线程
- 在`channelInactive`时停止对应的虚拟线程

### 2. SceneServer虚拟线程设计

#### BattleSession类
- 封装一个战斗的游戏逻辑处理
- 每个战斗会话对应一个虚拟线程
- 包含战斗参与者列表、战斗状态和消息队列

#### BattleSessionManager类
- 管理所有战斗会话的生命周期
- 使用单例模式管理全局战斗会话
- 提供创建、停止、查询战斗会话的接口

#### BattleManager类
- SceneServer中使用的战斗管理器
- 负责创建和管理战斗会话，每个战斗会话对应一个虚拟线程
- 处理玩家加入/离开战斗、开始/停止战斗等操作

#### BattleMessageHandler类
- 处理与战斗相关的消息，如创建战斗、加入战斗、战斗操作等
- 将战斗相关操作委托给BattleManager处理

## 使用示例

### GateServer中处理客户端连接

```java
@Override
public void channelActive(ChannelHandlerContext ctx) throws Exception {
    // 生成会话ID
    long sessionId = sessionIdGenerator.incrementAndGet();
    ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
    
    // 为该客户端连接创建并启动一个专用的虚拟线程
    virtualThreadHandler.startClientSession(sessionId, ctx);
    
    super.channelActive(ctx);
}
```

### SceneServer中处理战斗

```java
// 创建新战斗
long battleId = battleManager.createBattle("TeamBattle");

// 将玩家加入战斗
battleManager.addPlayerToBattle(playerId, playerName, battleId);

// 开始战斗
battleManager.startBattle(battleId);
```

## 优势

1. **轻量级**：虚拟线程非常轻量，可以为每个连接/战斗创建一个，而不会消耗太多资源
2. **简单直观**：每个独立业务实体对应一个虚拟线程，逻辑清晰，易于理解和维护
3. **无阻塞**：不需要等待线程池分配线程，每个实体有自己的线程，避免了排队等待
4. **符合设计理念**：充分发挥JDK21虚拟线程的特性，不将其当作传统线程池使用

## 注意事项

1. **资源管理**：虽然虚拟线程轻量，但仍需注意在连接/战斗结束时及时停止对应的虚拟线程
2. **异常处理**：确保虚拟线程中的异常被正确处理，避免导致线程静默失败
3. **消息顺序**：在单个客户端连接或战斗内部，消息处理顺序是有序的，但跨实体之间可能无法保证顺序

## 总结

通过这次重构，我们将虚拟线程的使用方式从传统线程池模式转变为更符合其设计理念的"一个独立业务实体对应一个虚拟线程"模式。这种设计更加符合Go语言协程的使用方式，充分发挥了JDK21虚拟线程轻量级的特性，提高了系统的并发处理能力和响应速度。