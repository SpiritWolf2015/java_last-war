package com.gzc.just.play.last.war.sceneserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.cs.CSToSS.CSToSS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 创建战斗消息反序列化器
 * 注：当前禁用，等待proto消息定义更新
 */
@Component
@MessageDeserializer(
    messageId = CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE,
    messageType = CSToSS.SSGameFuncSwitch.class,
    module = "scene-server",
    name = "CreateBattleDeserializer"
)
public class CreateBattleDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer {
    private static final Logger logger = LoggerFactory.getLogger(CreateBattleDeserializer.class);
    
    @Override
    public Object deserialize(byte[] bytes) {
        try {
            // 当前返回空值，实现待定
            // 注：proto中不存在AskCreateBattle消息定义
            logger.debug("CreateBattleDeserializer.deserialize called, returning null");
            return null;
        } catch (Exception e) {
            logger.error("Failed to parse CreateBattle message", e);
            return null;
        }
    }
}