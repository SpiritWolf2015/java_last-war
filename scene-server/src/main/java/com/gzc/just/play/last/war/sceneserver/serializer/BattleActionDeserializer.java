package com.gzc.just.play.last.war.sceneserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 战斗动作消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 1004, // BATTLE_ACTION
    messageType = byte[].class,
    module = "scene-server",
    name = "BattleActionDeserializer"
)
public class BattleActionDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(BattleActionDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
