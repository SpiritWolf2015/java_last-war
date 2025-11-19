package com.gzc.just.play.last.war.test.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 测试客户端的心跳响应消息反序列化器
 * 使用注解自动注册到反序列化器注册表
 */
@Component
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE,
    messageType = GSToGC.PingRet.class,
    module = "test-client"
)
public class TestPingRetMessageDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer {
    private static final Logger logger = LoggerFactory.getLogger(TestPingRetMessageDeserializer.class);
    
    @Override
    public Object deserialize(byte[] bytes) {
        try {
            return GSToGC.PingRet.parseFrom(bytes);
        } catch (Exception e) {
            logger.error("Failed to parse PingRet message", e);
            return null;
        }
    }
}