package com.gzc.just.play.last.war.sceneserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 创建战斗消息反序列化器
 * 处理来自CentralServer的创建战斗请求
 */
@Component
// 暂时禁用注解，因为proto消息ID常量需要在编译时确定
// @MessageDeserializer(
//     messageId = 16500, // eMsgToSSFromCS_CreateBattle
//     messageType = CSToSS.CreateBattle.class,
//     module = "scene-server",
//     name = "CreateBattleDeserializer"
// )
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