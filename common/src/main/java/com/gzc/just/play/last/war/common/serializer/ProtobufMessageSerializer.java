package com.gzc.just.play.last.war.common.serializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Protocol Buffers消息序列化器实现类
 * 提供与Unity客户端兼容的Protobuf序列化/反序列化功能
 * 重构后使用枚举反序列化器，避免switch语句膨胀和重复对象创建
 */
public class ProtobufMessageSerializer implements MessageSerializer {
    private static final Logger logger = LoggerFactory.getLogger(ProtobufMessageSerializer.class);
    
    /**
     * 构造函数
     */
    public ProtobufMessageSerializer() {
        logger.info("Created ProtobufMessageSerializer with {} supported message types", 
                   ProtobufDeserializers.getSupportedMessageIds().length);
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
        
        // 使用枚举反序列化器处理消息
        return ProtobufDeserializers.deserialize(messageId, bytes);
    }
}