package com.gzc.just.play.last.war.loginserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.gc.gctols.GCToLS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 登录请求消息反序列化器
 * 处理来自客户端的登录请求 (GCToLS.AskLogin)
 */
@Component
@MessageDeserializer(
    messageId = 40961, // eMsgToLSFromGC_AskLogin
    messageType = GCToLS.AskLogin.class,
    module = "login-server",
    name = "AskLoginDeserializer"
)
public class AskLoginDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<GCToLS.AskLogin> {
    private static final Logger logger = LoggerFactory.getLogger(AskLoginDeserializer.class);
    
    @Override
    public GCToLS.AskLogin deserialize(byte[] bytes) {
        try {
            return GCToLS.AskLogin.parseFrom(bytes);
        } catch (Exception e) {
            logger.error("Failed to parse AskLogin message", e);
            return null;
        }
    }
}
