package com.gzc.just.play.last.war.centralserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 服务器状态消息反序列化器 (Central Server)
 */
@Component
@MessageDeserializer(
    messageId = 3001, // SERVER_STATUS
    messageType = byte[].class,
    module = "central-server",
    name = "CentralServerStatusDeserializer"
)
public class ServerStatusDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(ServerStatusDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
