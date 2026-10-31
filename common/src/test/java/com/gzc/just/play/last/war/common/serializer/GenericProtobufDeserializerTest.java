package com.gzc.just.play.last.war.common.serializer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

class GenericProtobufDeserializerTest {

    private final GenericProtobufDeserializer<GCToCS.AskStartMatch> deserializer =
            new GenericProtobufDeserializer<>(GCToCS.AskStartMatch.class, 8284, "gate-server");

    @Test
    @DisplayName("空 payload SHALL 解析为默认实例，而不是被判为解析失败丢弃")
    void emptyPayloadReturnsDefaultInstance() {
        GCToCS.AskStartMatch message = deserializer.deserialize(new byte[0]);

        assertNotNull(message);
        assertEquals(GCToCS.AskStartMatch.getDefaultInstance(), message);
    }

    @Test
    @DisplayName("null payload SHALL 返回 null")
    void nullPayloadReturnsNull() {
        assertNull(deserializer.deserialize(null));
    }
}
