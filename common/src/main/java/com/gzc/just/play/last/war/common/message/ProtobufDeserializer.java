package com.gzc.just.play.last.war.common.message;

import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.Message;
import com.google.protobuf.Parser;

/**
 * Protobuf消息反序列化器
 */
public class ProtobufDeserializer<T extends Message> implements MessageDeserializer<T> {
    private final Parser<T> parser;
    
    public ProtobufDeserializer(Parser<T> parser) {
        this.parser = parser;
    }
    
    @Override
    public T deserialize(byte[] data) {
        try {
            return parser.parseFrom(data);
        } catch (InvalidProtocolBufferException e) {
            throw new RuntimeException("Failed to deserialize protobuf message", e);
        }
    }
}