package com.gzc.just.play.last.war.robot.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.buffer.ByteBuf;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Robot Reconnect Message Deserializer
 * 反序列化机器人重连消息
 */
@Component
public class RobotReconnectMessageDeserializer implements MessageDeserializer {
    
    @Override
    public Object deserialize(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        String message = new String(bytes, StandardCharsets.UTF_8);
        
        // For reconnect messages, simulate success or failure
        if ("RECONNECT".equals(message)) {
            // Simulate 70% success rate
            if (Math.random() < 0.7) {
                return "RECONNECT_SUCCESS";
            } else {
                return "RECONNECT_FAILED:Server temporarily unavailable";
            }
        }
        
        return "UNKNOWN_RECONNECT_MESSAGE";
    }
}