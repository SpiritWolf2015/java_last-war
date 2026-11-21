package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;

/** 直通反序列化器：返回原始字节数组，由适配器处理。 */
public class PassthroughMessageDeserializer implements MessageDeserializer {

    @Override
    public Object deserialize(byte[] bytes) {
        return bytes;
    }
}
