package com.gzc.just.play.last.war.common.message;

/**
 * 消息序列化器接口
 */
public interface MessageSerializer<T> {
    /**
     * 序列化消息
     * @param message 消息对象
     * @return 消息字节数组
     */
    byte[] serialize(T message);
}
