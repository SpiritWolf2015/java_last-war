package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.common.message.Message;

/**
 * 消息序列化接口
 * 提供统一的消息序列化和反序列化机制
 */
public interface MessageSerializer {
    
    /**
     * 将消息对象序列化为JSON字符串
     * 
     * @param message 消息对象
     * @return JSON字符串
     */
    String serialize(Object message);
    
    /**
     * 将JSON字符串反序列化为消息对象
     * 
     * @param json JSON字符串
     * @param messageId 消息ID
     * @return 消息对象
     */
    Object deserialize(String json, int messageId);
    
    /**
     * 将消息对象序列化为字节数组
     * 
     * @param message 消息对象
     * @return 字节数组
     */
    default byte[] serializeToBytes(Object message) {
        String json = serialize(message);
        return json != null ? json.getBytes() : null;
    }
    
    /**
     * 将字节数组反序列化为消息对象
     * 
     * @param bytes 字节数组
     * @param messageId 消息ID
     * @return 消息对象
     */
    default Object deserializeFromBytes(byte[] bytes, int messageId) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        String json = new String(bytes);
        return deserialize(json, messageId);
    }
}