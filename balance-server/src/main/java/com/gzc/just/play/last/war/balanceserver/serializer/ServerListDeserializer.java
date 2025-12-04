package com.gzc.just.play.last.war.balanceserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 服务器列表消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 2003, // SERVER_LIST
    messageType = byte[].class,
    module = "balance-server",
    name = "ServerListDeserializer"
)
public class ServerListDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(ServerListDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
