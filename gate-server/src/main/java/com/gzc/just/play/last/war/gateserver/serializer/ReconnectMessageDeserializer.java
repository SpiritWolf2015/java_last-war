package com.gzc.just.play.last.war.gateserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 重连游戏消息反序列化器
 * 使用注解自动注册到反序列化器注册表
 */
@MessageDeserializer(
    messageId = MessageConstants.CG_USER_RECONNECT_GAME,
    messageType = GCToCS.ReconnectToGame.class,
    module = "gate-server"
)
public class ReconnectMessageDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer {
    private static final Logger logger = LoggerFactory.getLogger(ReconnectMessageDeserializer.class);
    
    @Override
    public Object deserialize(byte[] bytes) {
        try {
            return GCToCS.ReconnectToGame.parseFrom(bytes);
        } catch (Exception e) {
            logger.error("Failed to parse ReconnectToGame message", e);
            return null;
        }
    }
}