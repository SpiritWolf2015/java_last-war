package com.gzc.just.play.last.war.robot.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.buffer.ByteBuf;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Robot Ask Return Message Deserializer
 * 反序列化机器人询问返回消息
 */
@Component
public class RobotAskRetMessageDeserializer implements MessageDeserializer {
    private final Map<String, String> answerMap = new HashMap<>();
    
    public RobotAskRetMessageDeserializer() {
        // Initialize common answers for simulation
        answerMap.put("What is the server status?", "ANSWER:Server is online and running");
        answerMap.put("How many active users?", "ANSWER:There are currently 125 active users");
        answerMap.put("What is the current time?", "ANSWER:Server time is " + System.currentTimeMillis());
        answerMap.put("Request game statistics", "ANSWER:Players online: 125, Games in progress: 45");
    }
    
    @Override
    public Object deserialize(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        String message = new String(bytes, StandardCharsets.UTF_8);
        
        // For simulation purposes, generate predefined answers for specific questions
        if (message.startsWith("ANSWER:")) {
            return message;
        } else if (message.startsWith("ASK_ERROR:")) {
            return message;
        }
        
        // Generate answer based on question content
        String question = message.substring(4); // Remove "ASK " prefix
        String answer = answerMap.getOrDefault(question, "ANSWER:Question not understood");
        
        return answer;
    }
}