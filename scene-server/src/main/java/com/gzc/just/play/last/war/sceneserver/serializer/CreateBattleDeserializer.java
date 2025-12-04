package com.gzc.just.play.last.war.sceneserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 创建战斗消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 1001, // CREATE_BATTLE
    messageType = byte[].class,
    module = "scene-server",
    name = "CreateBattleDeserializer"
)
public class CreateBattleDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(CreateBattleDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
