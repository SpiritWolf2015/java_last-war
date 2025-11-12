package com.gzc.just.play.last.war.common.serializer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * JSON消息序列化实现
 */
@Component
@Slf4j
public class JsonMessageSerializer implements MessageSerializer {
    
    private final ObjectMapper objectMapper;
    
    public JsonMessageSerializer() {
        this.objectMapper = new ObjectMapper();
    }
    
    @Override
    public String serialize(Object message) {
        try {
            if (message == null) {
                return null;
            }
            return objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException e) {
            log.error("Error serializing message: {}", message, e);
            return null;
        } catch (Exception e) {
            log.error("Unexpected error serializing message: {}", message, e);
            return null;
        }
    }
    
    @Override
    public Object deserialize(String json, int messageId) {
        try {
            if (json == null || json.isEmpty()) {
                return null;
            }
            
            // 根据消息ID决定反序列化的目标类型
            Class<?> targetClass = getClassForMessageId(messageId);
            if (targetClass == null) {
                log.warn("Unknown message ID: {}", messageId);
                return null;
            }
            
            return objectMapper.readValue(json, targetClass);
        } catch (Exception e) {
            log.error("Error deserializing message: {}", json, e);
            return null;
        }
    }
    
    /**
     * 根据消息ID获取对应的类
     * 这个方法需要根据实际的消息类来映射
     */
    private Class<?> getClassForMessageId(int messageId) {
        // 这里只提供一个简单的示例，实际使用中应该根据项目的消息ID来映射具体的类
        // 可以使用Map或者switch-case来实现
        
        // 示例：假设有一些消息类型
        switch (messageId) {
            // LoginServer相关消息
            case 1001: return Object.class; // GS2LS_ASK_LOGIN
            case 1002: return Object.class; // LS2GS_ASK_LOGIN_RET
            
            // GateServer相关消息
            case 2001: return Object.class; // CG2GS_*
            case 2002: return Object.class; // GS2CG_*
            
            // SceneServer相关消息
            case 3001: return Object.class; // GS2SS_*
            case 3002: return Object.class; // SS2GS_*
            
            default:
                return Object.class; // 默认返回Object，由调用者处理
        }
    }
}