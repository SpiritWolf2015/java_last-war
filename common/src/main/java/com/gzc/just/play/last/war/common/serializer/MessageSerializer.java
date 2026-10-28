package com.gzc.just.play.last.war.common.serializer;

/**
 * 消息序列化与反序列化接口。
 * 提供统一的消息转换处理机制。
 */
public interface MessageSerializer {
    
    /**
     * 将消息对象序列化为 JSON 字符串。
     * 
     * @param message 待序列化的消息对象
     * @return 消息的 JSON 字符串表示
     */
    String serialize(Object message);

    /**
     * 将消息对象序列化为字节数组。
     * 
     * @param message 待序列化的消息对象
     * @return 消息的字节数组表示
     */
    default byte[] serializeToBytes(Object message) {
        String json = serialize(message);
        return json != null ? json.getBytes() : null;
    }

}
