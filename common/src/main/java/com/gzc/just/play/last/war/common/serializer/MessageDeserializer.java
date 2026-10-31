package com.gzc.just.play.last.war.common.serializer;

/**
 * 消息反序列化器接口
 * 提供通用的消息反序列化功能
 * @param <T> 消息类型
 */
public interface MessageDeserializer<T> {
    /**
     * 反序列化消息字节数组
     * @param bytes 消息字节数组
     * @return 反序列化后的消息对象
     */
    T deserialize(byte[] bytes);
}
