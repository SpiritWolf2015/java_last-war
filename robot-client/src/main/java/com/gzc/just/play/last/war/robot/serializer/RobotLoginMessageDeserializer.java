package com.gzc.just.play.last.war.robot.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.buffer.ByteBuf;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Robot Login Message Deserializer
 * 反序列化机器人登录消息
 */
@Component
public class RobotLoginMessageDeserializer implements MessageDeserializer {
    
    @Override
    public Object deserialize(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        String message = new String(bytes, StandardCharsets.UTF_8);
        
        // For login messages, we simulate success or failure based on content
        if (message.startsWith("LOGIN:")) {
            String[] parts = message.split(":");
            if (parts.length >= 2) {
                String username = parts[1].trim();
                
                // For simulation purposes, accept login for certain usernames
                if (username.startsWith("robot_") || username.startsWith("bot_")) {
                    return "LOGIN_SUCCESS:Welcome " + username + "!";
                } else {
                    return "LOGIN_FAILED:Invalid username or password";
                }
            }
        }
        
        return "LOGIN_FAILED:Invalid login format";
    }
}