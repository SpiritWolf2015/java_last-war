package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Protocol Buffers消息序列化器实现类
 * 提供与Unity客户端兼容的Protobuf序列化/反序列化功能
 * 重构后使用反序列化器注册机制，避免switch语句膨胀
 */
public class ProtobufMessageSerializer implements MessageSerializer {
    private static final Logger logger = LoggerFactory.getLogger(ProtobufMessageSerializer.class);
    
    // 消息ID到反序列化器的映射
    private final Map<Integer, MessageDeserializer<?>> deserializers = new HashMap<>();
    
    /**
     * 构造函数，初始化默认的反序列化器
     */
    public ProtobufMessageSerializer() {
        // 注册默认的反序列化器
        registerDefaultDeserializers();
    }
    
    /**
     * 注册默认的反序列化器
     */
    private void registerDefaultDeserializers() {
        // 注册登录请求反序列化器
        registerDeserializer(ProtobufMessageDeserializer.Factory.createLoginDeserializer());
        
        // 注册重连游戏请求反序列化器
        registerDeserializer(ProtobufMessageDeserializer.Factory.createReconnectDeserializer());
        
        // 注册通用响应反序列化器
        registerDeserializer(ProtobufMessageDeserializer.Factory.createAskRetDeserializer());
        
        // 注释掉心跳响应反序列化器，因为客户端到服务器的心跳请求尚未定义
        // registerDeserializer(ProtobufMessageDeserializer.Factory.createPingRetDeserializer());
        
        // 注释掉用户基本信息反序列化器，因为不是所有服务都需要
        // registerDeserializer(ProtobufMessageDeserializer.Factory.createUserBaseInfoDeserializer());
    }
    
    /**
     * 注册消息反序列化器
     * @param deserializer 消息反序列化器
     * @param <T> 消息类型
     */
    public <T> void registerDeserializer(MessageDeserializer<T> deserializer) {
        deserializers.put(deserializer.getMessageId(), deserializer);
        logger.debug("Registered deserializer for message type: {} with ID: {}", 
                    deserializer.getMessageType().getSimpleName(), deserializer.getMessageId());
    }
    
    @Override
    public String serialize(Object message) {
        if (message == null) {
            return null;
        }
        
        // 对于Protobuf消息，可以尝试转换为文本用于调试
        try {
            if (message instanceof com.google.protobuf.GeneratedMessageV3) {
                // 对于真正的Protobuf消息，可以尝试转换为文本用于调试
                return message.toString();
            } else {
                // 对于普通Java对象，使用toString()
                return message.toString();
            }
        } catch (Exception e) {
            logger.error("Protobuf消息序列化为字符串错误", e);
            return null;
        }
    }
    
    @Override
    public Object deserialize(String json, int messageId) {
        // 这种反序列化方式主要用于调试
        logger.debug("尝试从JSON反序列化消息: messageId={}", messageId);
        return null; // 不支持从JSON反序列化Protobuf
    }
    
    @Override
    public byte[] serializeToBytes(Object message) {
        if (message == null) {
            return null;
        }
        
        try {
            // 直接使用Protobuf序列化
            if (message instanceof com.google.protobuf.GeneratedMessageV3) {
                // 直接是Protobuf消息，直接序列化
                return ((com.google.protobuf.GeneratedMessageV3) message).toByteArray();
            } else {
                logger.error("未知消息类型，无法序列化: {}", message.getClass().getName());
                return null;
            }
        } catch (Exception e) {
            logger.error("消息序列化为字节数组错误", e);
            return null;
        }
    }
    
    @Override
    public Object deserializeFromBytes(byte[] bytes, int messageId) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        // 查找对应的反序列化器
        MessageDeserializer<?> deserializer = deserializers.get(messageId);
        if (deserializer == null) {
            logger.error("No deserializer found for message ID: {}", messageId);
            return null;
        }
        
        // 使用反序列化器处理消息
        return deserializer.deserialize(bytes);
    }
    
    
}