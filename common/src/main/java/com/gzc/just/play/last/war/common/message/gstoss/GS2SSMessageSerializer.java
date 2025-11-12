package com.gzc.just.play.last.war.common.message.gstoss;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * GateServer到SceneServer的消息序列化工具
 */
public class GS2SSMessageSerializer {
    private static final Logger logger = LoggerFactory.getLogger(GS2SSMessageSerializer.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    
    /**
     * 将消息对象序列化为字节数组
     */
    public static byte[] serialize(Object message) {
        try {
            return objectMapper.writeValueAsString(message).getBytes(StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.error("Failed to serialize message: {}", message, e);
            return null;
        }
    }
    
    /**
     * 根据消息ID反序列化消息对象
     */
    public static Object deserialize(int messageId, byte[] data) {
        try {
            String jsonStr = new String(data, StandardCharsets.UTF_8);
            
            switch (messageId) {
                case GS2SSMessageId.GS_TO_SS_ASK_REGISTER:
                    return objectMapper.readValue(jsonStr, GS2SSAskRegister.class);
                case GS2SSMessageId.GS_TO_SS_ASK_PING:
                    return objectMapper.readValue(jsonStr, GS2SSAskPing.class);
                case GS2SSMessageId.GS_TO_SS_REPORT_GC_MSG:
                    return objectMapper.readValue(jsonStr, GS2SSReportGCMsg.class);
                default:
                    logger.warn("Unknown message ID: {}", messageId);
                    return null;
            }
        } catch (IOException e) {
            logger.error("Failed to deserialize message with ID: {}", messageId, e);
            return null;
        }
    }
}