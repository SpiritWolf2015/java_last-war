package com.gzc.just.play.last.war.centralserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 用户消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 3002, // USER_MESSAGE
    messageType = byte[].class,
    module = "central-server",
    name = "UserMessageDeserializer"
)
public class UserMessageDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(UserMessageDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
