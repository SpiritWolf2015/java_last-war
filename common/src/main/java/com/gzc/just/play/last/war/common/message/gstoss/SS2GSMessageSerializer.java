package com.gzc.just.play.last.war.common.message.gstoss;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * SceneServer到GateServer的消息序列化工具
 */
public class SS2GSMessageSerializer {
    private static final Logger logger = LoggerFactory.getLogger(SS2GSMessageSerializer.class);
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
                case SS2GSMessageId.SS_TO_GS_ASK_REGISTER_RET:
                    return objectMapper.readValue(jsonStr, SS2GSAskRegisterRet.class);
                case SS2GSMessageId.SS_TO_GS_ASK_PING_RET:
                    return objectMapper.readValue(jsonStr, SS2GSAskPingRet.class);
                case SS2GSMessageId.SS_TO_GS_ORDER_POST_TO_GC:
                    return objectMapper.readValue(jsonStr, SS2GSOrderPostToGC.class);
                case SS2GSMessageId.SS_TO_GS_ORDER_KICKOUT_GC:
                    return objectMapper.readValue(jsonStr, SS2GSOrderKickoutGC.class);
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