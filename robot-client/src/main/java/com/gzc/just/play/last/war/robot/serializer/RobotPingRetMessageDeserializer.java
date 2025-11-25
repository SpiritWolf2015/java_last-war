package com.gzc.just.play.last.war.robot.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.buffer.ByteBuf;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Robot Ping Return Message Deserializer
 * 反序列化机器人Ping响应消息
 */
@Component
public class RobotPingRetMessageDeserializer implements MessageDeserializer {
    
    @Override
    public Object deserialize(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        String message = new String(bytes, StandardCharsets.UTF_8);
        
        // For ping messages, simulate PONG response or timeout
        if ("PING".equals(message)) {
            // Simulate occasional timeouts
            if (Math.random() < 0.1) { // 10% chance of timeout
                return "PING_TIMEOUT";
            } else {
                return "PONG";
            }
        }
        
        return "UNKNOWN_PING_MESSAGE";
    }
}