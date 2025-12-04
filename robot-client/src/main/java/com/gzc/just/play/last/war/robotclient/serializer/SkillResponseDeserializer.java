package com.gzc.just.play.last.war.robotclient.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 技能响应消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 1004, // SKILL_RESPONSE
    messageType = byte[].class,
    module = "robot-client",
    name = "SkillResponseDeserializer"
)
public class SkillResponseDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(SkillResponseDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
