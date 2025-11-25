package com.gzc.just.play.last.war.robot.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.robot.handler.*;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Robot Message Deserializer Factory
 * 为机器人客户端提供消息反序列化功能
 */
@Component
public class RobotMessageDeserializerFactory implements MessageDeserializer {
    private final Map<String, Class<?>> handlerMap = new HashMap<>();
    
    public RobotMessageDeserializerFactory() {
        // Initialize handler mappings
        handlerMap.put("LOGIN_SUCCESS", RobotLoginHandler.class);
        handlerMap.put("LOGIN_FAILED", RobotLoginHandler.class);
        handlerMap.put("PONG", RobotPingRetHandler.class);
        handlerMap.put("PING_TIMEOUT", RobotPingRetHandler.class);
        handlerMap.put("ANSWER", RobotAskRetHandler.class);
        handlerMap.put("ASK_ERROR", RobotAskRetHandler.class);
        handlerMap.put("RECONNECT_SUCCESS", RobotReconnectHandler.class);
        handlerMap.put("RECONNECT_FAILED", RobotReconnectHandler.class);
        handlerMap.put("CONNECTION_LOST", RobotReconnectHandler.class);
    }
    
    @Override
    public Object deserialize(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        // Simple string-based deserialization
        String message = new String(bytes, StandardCharsets.UTF_8);
        
        // Determine message type based on content
        String messageType = determineMessageType(message);
        
        return message;
    }
    
    private String determineMessageType(String message) {
        if (message.startsWith("LOGIN")) {
            return "LOGIN";
        } else if (message.equals("PONG") || message.equals("PING_TIMEOUT")) {
            return "PING";
        } else if (message.startsWith("ANSWER") || message.startsWith("ASK_ERROR")) {
            return "ASK";
        } else if (message.startsWith("RECONNECT") || message.equals("CONNECTION_LOST")) {
            return "RECONNECT";
        }
        
        return "UNKNOWN";
    }
    
    /**
     * Get appropriate handler for the message type
     */
    public Class<?> getHandlerClass(String messageType) {
        return handlerMap.get(messageType);
    }
}