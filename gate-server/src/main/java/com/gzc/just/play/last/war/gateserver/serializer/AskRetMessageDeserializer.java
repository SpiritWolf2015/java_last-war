package com.gzc.just.play.last.war.gateserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 通用响应消息反序列化器
 * 使用注解自动注册到反序列化器注册表
 */
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE,
//        messageId = MessageConstants.GS_LOGIN_RESP,
    messageType = GSToGC.AskRet.class,
    module = "gate-server"
)
public class AskRetMessageDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer {
    private static final Logger logger = LoggerFactory.getLogger(AskRetMessageDeserializer.class);
    
    @Override
    public Object deserialize(byte[] bytes) {
        try {
            return GSToGC.AskRet.parseFrom(bytes);
        } catch (Exception e) {
            logger.error("Failed to parse AskRet message", e);
            return null;
        }
    }
}