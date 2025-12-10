package com.gzc.just.play.last.war.common.serializer;

import com.google.protobuf.MessageLite;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Protobuf消息序列化器
 * 实现基于Protobuf的消息序列化和反序列化
 */
public class ProtobufMessageSerializer implements MessageSerializer {
    private static final Logger logger = LoggerFactory.getLogger(ProtobufMessageSerializer.class);

    @Override
    public String serialize(Object message) {
        if (message == null) {
            return null;
        }
        
        if (message instanceof MessageLite) {
            return ((MessageLite) message).toString();
        }
        
        // 对于非Protobuf对象，使用默认的toString方法
        return message.toString();
    }

    @Override
    public byte[] serializeToBytes(Object message) {
        if (message == null) {
            return null;
        }
        
        if (message instanceof MessageLite) {
            return ((MessageLite) message).toByteArray();
        }
        
        // 对于非Protobuf对象，返回null或使用其他序列化方式
        logger.error("Object is not a Protobuf message: {}", message.getClass().getName());
        return null;
    }

}