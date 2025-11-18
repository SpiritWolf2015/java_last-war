package com.gzc.just.play.last.war.common.serializer;

import java.util.function.Function;

/**
 * Protocol Buffers消息反序列化器
 * 提供通用的Protobuf消息反序列化功能
 * @param <T> 消息类型
 */
public class ProtobufDeserializer<T> implements MessageDeserializer {
    private final Class<T> messageType;
    private final int messageId;
    private final Function<byte[], T> deserializer;
    
    /**
     * 构造函数
     * @param messageType 消息类型
     * @param messageId 消息ID
     * @param deserializer 反序列化函数
     */
    public ProtobufDeserializer(Class<T> messageType, int messageId, Function<byte[], T> deserializer) {
        this.messageType = messageType;
        this.messageId = messageId;
        this.deserializer = deserializer;
    }
    
    /**
     * 反序列化消息字节数组
     * @param bytes 消息字节数组
     * @return 反序列化后的消息对象
     */
    @Override
    public Object deserialize(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        try {
            return deserializer.apply(bytes);
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize message of type " + messageType.getName(), e);
        }
    }
    
    /**
     * 获取消息类型
     * @return 消息类型
     */
    public Class<T> getMessageType() {
        return messageType;
    }
    
    /**
     * 获取消息ID
     * @return 消息ID
     */
    public int getMessageId() {
        return messageId;
    }
}