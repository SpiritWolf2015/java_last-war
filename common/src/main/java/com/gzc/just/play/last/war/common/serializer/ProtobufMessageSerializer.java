package com.gzc.just.play.last.war.common.serializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Protocol Buffers消息序列化器实现类
 * 提供与Unity客户端兼容的Protobuf序列化/反序列化功能
 * 重构后使用模块化工厂模式，每个模块只负责自己需要的消息类型
 */
public class ProtobufMessageSerializer implements MessageSerializer {
    private static final Logger logger = LoggerFactory.getLogger(ProtobufMessageSerializer.class);
    
    // 当前模块的工厂实例
    private final MessageDeserializerFactory factory;
    
    /**
     * 默认构造函数，自动发现工厂
     */
    public ProtobufMessageSerializer() {
        // 自动发现并注册所有工厂
        MessageDeserializerFactory.discoverFactories();
        
        // 获取当前模块的工厂
        String moduleName = getCurrentModuleName();
        this.factory = MessageDeserializerFactory.getFactory(moduleName);
        
        if (factory != null) {
            logger.info("Created ProtobufMessageSerializer for module: {} with {} supported message types", 
                       moduleName, factory.getSupportedMessageIds().length);
        } else {
            logger.warn("No factory found for module: {}, falling back to common deserializer", moduleName);
            // 可以在这里提供一个默认的工厂或者使用枚举方式作为后备
        }
    }
    
    /**
     * 带模块名的构造函数
     * @param moduleName 模块名称
     */
    public ProtobufMessageSerializer(String moduleName) {
        MessageDeserializerFactory.discoverFactories();
        this.factory = MessageDeserializerFactory.getFactory(moduleName);
        
        if (factory != null) {
            logger.info("Created ProtobufMessageSerializer for module: {} with {} supported message types", 
                       moduleName, factory.getSupportedMessageIds().length);
        } else {
            logger.warn("No factory found for module: {}", moduleName);
        }
    }
    
    /**
     * 获取当前模块名称
     * @return 模块名称
     */
    private String getCurrentModuleName() {
        // 通过检查调用栈来确定当前模块
        StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();
        for (StackTraceElement element : stackTrace) {
            String className = element.getClassName();
            
            if (className.contains("gate-server")) {
                return "gate-server";
            } else if (className.contains("test-client")) {
                return "test-client";
            } else if (className.contains("scene-server")) {
                return "scene-server";
            }
            // 可以继续添加其他模块...
        }
        
        // 默认返回gate-server
        return "gate-server";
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
        
        // 使用模块工厂创建反序列化器并处理消息
        if (factory != null) {
            MessageDeserializer deserializer = factory.createDeserializer(messageId);
            if (deserializer != null) {
                return deserializer.deserialize(bytes);
            }
        }
        
        logger.error("No deserializer found for message ID: {} in module: {}", messageId, getCurrentModuleName());
        return null;
    }
}