package com.lastwar.loginserver.message;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzc.just.play.last.war.common.message.Message;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * GateServer到LoginServer的消息序列化工具
 */
@Component
@Slf4j
public class GS2LSMessageSerializer {
    private final ObjectMapper objectMapper;

    public GS2LSMessageSerializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 序列化消息为JSON字符串
     */
    public String serialize(Message message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (IOException e) {
            log.error("Failed to serialize message: {}", message, e);
            throw new RuntimeException("Failed to serialize message", e);
        }
    }

    /**
     * 从JSON字符串反序列化消息
     */
    public Message deserialize(String json, int messageId) {
        try {
            Class<? extends Message> messageClass = getMessageClass(messageId);
            if (messageClass == null) {
                log.error("Unknown message ID: {}", messageId);
                return null;
            }
            return objectMapper.readValue(json, messageClass);
        } catch (IOException e) {
            log.error("Failed to deserialize message: {}", json, e);
            throw new RuntimeException("Failed to deserialize message", e);
        }
    }

    /**
     * 根据消息ID获取消息类
     */
    private Class<? extends Message> getMessageClass(int messageId) {
        return switch (messageId) {
            case GS2LSMessageId.GS2LS_ASK_LOGIN -> GS2LSAskLogin.class;
            case GS2LSMessageId.GS2LS_NOTIFY_LOGOUT -> Message.class;
            case GS2LSMessageId.GS2LS_ASK_VERIFY_SESSION -> GS2LSAskVerifySession.class;
            case GS2LSMessageId.GS2LS_ASK_PING -> Message.class;
            case GS2LSMessageId.GS2LS_ASK_REGISTER -> GS2LSAskRegister.class;
            default -> null;
        };
    }
}