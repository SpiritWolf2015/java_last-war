package com.gzc.just.play.last.war.sceneserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 离开战斗消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 1003, // LEAVE_BATTLE
    messageType = byte[].class,
    module = "scene-server",
    name = "LeaveBattleDeserializer"
)
public class LeaveBattleDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(LeaveBattleDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
