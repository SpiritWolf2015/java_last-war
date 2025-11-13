package com.gzc.just.play.last.war.common.serializer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JsonMessageSerializer implements MessageSerializer {
    private static final Logger log = LoggerFactory.getLogger(JsonMessageSerializer.class);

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

    private Class<?> getClassForMessageId(int messageId) {

        switch (messageId) {

            case 1001: return Object.class; 
            case 1002: return Object.class; 

            case 2001: return Object.class; 
            case 2002: return Object.class; 

            case 3001: return Object.class; 
            case 3002: return Object.class; 

            default:
                return Object.class; 
        }
    }
}
