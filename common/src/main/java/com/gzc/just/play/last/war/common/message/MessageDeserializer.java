package com.gzc.just.play.last.war.common.message;

/**
 * 消息反序列化器接口
 */
public interface MessageDeserializer<T> {
    /**
     * 反序列化消息
     * @param data 消息字节数组
     * @return 消息对象
     */
    T deserialize(byte[] data);
}
