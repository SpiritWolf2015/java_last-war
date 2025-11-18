package com.gzc.just.play.last.war.common.serializer;

/**
 * 消息反序列化器接口
 * 负责将字节数据反序列化为特定的消息对象
 */
public interface MessageDeserializer<T> {
    
    /**
     * 反序列化消息
     * @param bytes 消息字节数据
     * @return 消息对象
     */
    T deserialize(byte[] bytes);
    
    /**
     * 获取支持的消息类型
     * @return 消息类型Class对象
     */
    Class<T> getMessageType();
    
    /**
     * 获取支持的消息ID
     * @return 消息ID
     */
    int getMessageId();
}