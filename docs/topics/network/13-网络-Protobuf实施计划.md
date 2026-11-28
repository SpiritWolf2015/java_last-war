---
status: current
owner: lastwar-docs
token: docs
updated: 2026-11-28
---

# ProtoBuf实现计划

## 概述
本文档提供在Java服务器中实现ProtoBuf序列化的具体方案，以解决与Unity客户端的协议兼容性问题。

## 1. 技术背景

### 1.1 ProtoBuf简介
Protocol Buffers(ProtoBuf)是Google开发的一种数据序列化格式，具有以下特点：
- 高效的二进制序列化
- 强类型定义
- 语言无关性
- 向前/向后兼容性

### 1.2 客户端使用情况
Unity客户端已经完整使用ProtoBuf进行消息序列化，所有消息定义在`Client2015021/Assets/ProtobuMsg/`目录下，分为以下几类：
- GCToCS: 客户端到中心服务器
- GSToGC: 中心服务器到客户端
- GCToSS: 客户端到场景服务器
- SSToGC: 场景服务器到客户端
- GCToBS: 客户端到负载均衡服务器
- BSToGC: 负载均衡服务器到客户端

## 2. 实现方案

### 2.1 添加ProtoBuf依赖

在所有相关模块的pom.xml中添加ProtoBuf依赖：

```xml
<dependency>
    <groupId>com.google.protobuf</groupId>
    <artifactId>protobuf-java</artifactId>
    <version>3.19.4</version>
</dependency>
```

### 2.2 生成Java ProtoBuf类

有两种方案生成Java ProtoBuf类：

#### 方案1: 从.proto文件生成
1. 提取Unity客户端的.proto文件
2. 使用protoc工具生成Java类
3. 将生成的Java类添加到项目中

#### 方案2: 基于C#定义手动创建Java类
1. 分析Unity客户端的C# ProtoBuf类定义
2. 手动创建对应的Java类
3. 使用@ProtoContract和@ProtoMember注解标记

**推荐方案2**，因为更容易控制生成的Java类结构，且不需要额外的构建步骤。

### 2.3 实现ProtoBuf消息序列化器

创建`ProtobufMessageSerializer`类，实现`MessageSerializer`接口：

```java
package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageSerializer;
import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.MessageLite;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Protocol Buffers message serializer implementation.
 * Provides compatibility with Unity client which uses ProtoBuf.
 */
public class ProtobufMessageSerializer implements MessageSerializer {
    private static final Logger log = LoggerFactory.getLogger(ProtobufMessageSerializer.class);
    
    private final MessageFactory messageFactory;
    
    public ProtobufMessageSerializer(MessageFactory messageFactory) {
        this.messageFactory = messageFactory;
    }
    
    @Override
    public String serialize(Object message) {
        // For ProtoBuf, we primarily use serializeToBytes
        // This method returns a base64 encoded string representation
        if (message == null) {
            return null;
        }
        
        try {
            if (message instanceof MessageLite) {
                byte[] bytes = ((MessageLite) message).toByteArray();
                return java.util.Base64.getEncoder().encodeToString(bytes);
            }
            log.warn("Unsupported message type for ProtoBuf serialization: {}", message.getClass().getSimpleName());
            return null;
        } catch (Exception e) {
            log.error("Error serializing message with ProtoBuf", e);
            return null;
        }
    }
    
    @Override
    public Object deserialize(String json, int messageId) {
        // This method is not used for ProtoBuf
        // We use deserializeFromBytes instead
        return null;
    }
    
    @Override
    public byte[] serializeToBytes(Object message) {
        if (message == null) {
            return null;
        }
        
        try {
            if (message instanceof MessageLite) {
                return ((MessageLite) message).toByteArray();
            }
            log.warn("Unsupported message type for ProtoBuf serialization: {}", message.getClass().getSimpleName());
            return null;
        } catch (Exception e) {
            log.error("Error serializing message with ProtoBuf", e);
            return null;
        }
    }
    
    @Override
    public Object deserializeFromBytes(byte[] bytes, int messageId) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        try {
            // Use message factory to create appropriate message type
            MessageLite.Builder builder = messageFactory.createBuilder(messageId);
            if (builder != null) {
                return builder.mergeFrom(bytes).build();
            }
            
            log.warn("Unknown message ID for ProtoBuf deserialization: {}", messageId);
            return null;
        } catch (InvalidProtocolBufferException e) {
            log.error("Error deserializing message with ProtoBuf: messageId={}", messageId, e);
            return null;
        } catch (Exception e) {
            log.error("Unexpected error during ProtoBuf deserialization: messageId={}", messageId, e);
            return null;
        }
    }
}
```

### 2.4 实现ProtoBuf消息工厂

创建`ProtoBufMessageFactory`类，用于根据消息ID创建相应的ProtoBuf消息：

```java
package com.gzc.just.play.last.war.common.factory;

import com.google.protobuf.MessageLite;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Factory for creating Protocol Buffers messages based on message ID.
 */
@Component
public class ProtoBufMessageFactory {
    private static final Logger log = LoggerFactory.getLogger(ProtoBufMessageFactory.class);
    
    /**
     * Creates a new message builder based on the message ID.
     * 
     * @param messageId the ID of the message
     * @return a new message builder, or null if the message ID is unknown
     */
    public MessageLite.Builder createBuilder(int messageId) {
        switch (messageId) {
            // Client to Server messages
            case 8193: // eMsgToGSToCSFromGC_AskLogin
                return LoginRequest.newBuilder();
            case 8197: // eMsgToGSToCSFromGC_AskQuickBattle
                return QuickBattleRequest.newBuilder();
            case 8201: // eMsgToGSToCSFromGC_AskSelectHero
                return SelectHeroRequest.newBuilder();
            case 8200: // eMsgToGSToCSFromGC_AskReadyBattle
                return ReadyBattleRequest.newBuilder();
            case 8204: // eMsgToGSToCSFromGC_ReportLoadBattleComplete
                return LoadCompleteRequest.newBuilder();
            
            // Server to Client messages
            case 1: // eMsgToGCFromGS_GCAskPingRet
                return PingResponse.newBuilder();
            case 2: // eMsgToGCFromGS_NotifyUserBaseInfo
                return UserBaseInfo.newBuilder();
            case 5: // eMsgToGCFromGS_GCAskRet
                return GeneralResponse.newBuilder();
            case 10: // eMsgToGCFromGS_NotifyBattleStateChange
                return BattleStateChange.newBuilder();
            
            default:
                log.warn("Unknown message ID: {}", messageId);
                return null;
        }
    }
}
```

### 2.5 修改消息编码/解码器

更新`MessageEncoder`和`MessageDecoder`以支持ProtoBuf格式：

```java
// MessageEncoder.java
@Override
protected void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
    // Get message ID and body
    int messageId = msg.getMessageId();
    byte[] body;
    
    // Use ProtoBuf serializer if available
    if (protobufMessageSerializer != null) {
        body = protobufMessageSerializer.serializeToBytes(msg.getBody());
    } else {
        // Fallback to JSON
        String json = jsonMessageSerializer.serialize(msg.getBody());
        body = json != null ? json.getBytes(StandardCharsets.UTF_8) : new byte[0];
    }
    
    // Write message length
    out.writeInt(body.length);
    // Write message ID
    out.writeInt(messageId);
    // Write message body
    out.writeBytes(body);
}

// MessageDecoder.java
@Override
protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
    // Ensure we have enough bytes to read the header
    if (in.readableBytes() < 8) { // 4 bytes length + 4 bytes message ID
        return;
    }
    
    // Mark the current position
    in.markReaderIndex();
    
    // Read the length
    int length = in.readInt();
    
    // Check if we have enough bytes for the complete message
    if (in.readableBytes() < length + 4) { // +4 for message ID
        in.resetReaderIndex();
        return;
    }
    
    // Read the message ID
    int messageId = in.readInt();
    
    // Read the message body
    byte[] bodyBytes = new byte[length];
    in.readBytes(bodyBytes);
    
    // Create the message
    Message message = new Message(messageId, bodyBytes);
    out.add(message);
}
```

### 2.6 更新消息常量

修改`MessageConstants.java`中的消息ID，使其与Unity客户端匹配：

```java
// Client to Server messages
public static final int CG_USER_LOGIN = 8193;           // eMsgToGSToCSFromGC_AskLogin
public static final int CG_ENTER_BATTLE = 8197;         // eMsgToGSToCSFromGC_AskQuickBattle
public static final int CG_SELECT_HERO = 8201;          // eMsgToGSToCSFromGC_AskSelectHero
public static final int CG_HERO_READY = 8200;           // eMsgToGSToCSFromGC_AskReadyBattle
public static final int CG_LOAD_COMPLETE = 8204;         // eMsgToGSToCSFromGC_ReportLoadBattleComplete

// Server to Client messages
public static final int GS_USER_LOGIN_RESP = 5;         // eMsgToGCFromGS_GCAskRet
public static final int GS_NOTIFY_USER_BASE_INFO = 2;   // eMsgToGCFromGS_NotifyUserBaseInfo
public static final int GS_BATTLE_STATE_CHANGE = 10;    // eMsgToGCFromGS_NotifyBattleStateChange
public static final int GS_HEARTBEAT_RESP = 1;          // eMsgToGCFromGS_GCAskPingRet
```

## 3. 实施步骤

### 3.1 第一阶段：基础框架
1. 添加ProtoBuf依赖
2. 创建基础的ProtoBuf消息类（仅实现登录和心跳等核心消息）
3. 实现ProtoBufMessageSerializer
4. 实现ProtoBufMessageFactory
5. 更新消息编码/解码器

### 3.2 第二阶段：核心消息
1. 实现登录相关消息
2. 实现战斗相关消息
3. 实现英雄选择相关消息
4. 测试基本功能兼容性

### 3.3 第三阶段：完整消息集
1. 实现所有消息类型
2. 全面测试兼容性
3. 性能优化
4. 错误处理完善

## 4. 测试方案

### 4.1 单元测试
1. 测试ProtoBuf序列化/反序列化
2. 测试消息工厂的创建功能
3. 测试编码/解码器的正确性

### 4.2 集成测试
1. 测试与Unity客户端的基本通信
2. 测试登录流程
3. 测试战斗流程

### 4.3 性能测试
1. 对比ProtoBuf与JSON的性能
2. 测试高并发场景
3. 内存使用分析

## 5. 风险评估

### 5.1 技术风险
- ProtoBuf消息类型定义复杂，容易出现定义不一致
- 序列化/反序列化可能出现版本兼容性问题
- 性能可能低于预期

### 5.2 风险缓解措施
- 使用自动化测试验证消息定义的一致性
- 实现版本检查机制
- 进行性能测试和优化

## 6. 结论

实现ProtoBuf序列化是解决Java服务器与Unity客户端兼容性问题的关键步骤。本计划提供了一个系统性的实施方案，可以分阶段逐步实现，降低实施风险。

成功实施后，Java服务器将能够与Unity客户端进行通信，为实现完全替代C++服务器的目标奠定基础。