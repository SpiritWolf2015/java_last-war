package com.gzc.just.play.last.war.common.message;

import com.google.protobuf.Message;

/**
 * Protobuf消息序列化器
 */
public class ProtobufMessageSerializer<T extends Message> implements MessageSerializer<T> {
    @Override
    public byte[] serialize(T message) {
        return message.toByteArray();
    }
}