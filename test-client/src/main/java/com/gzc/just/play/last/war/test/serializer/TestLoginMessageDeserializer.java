package com.gzc.just.play.last.war.test.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 测试客户端的登录消息反序列化器
 * 使用注解自动注册到反序列化器注册表
 */
@MessageDeserializer(
    messageId = MessageConstants.CG_USER_LOGIN,
    messageType = GCToCS.Login.class,
    module = "test-client"
)
public class TestLoginMessageDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer {
    private static final Logger logger = LoggerFactory.getLogger(TestLoginMessageDeserializer.class);
    
    @Override
    public Object deserialize(byte[] bytes) {
        try {
            return GCToCS.Login.parseFrom(bytes);
        } catch (Exception e) {
            logger.error("Failed to parse Login message", e);
            return null;
        }
    }
}