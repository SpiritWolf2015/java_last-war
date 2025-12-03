package com.gzc.just.play.last.war.robotclient.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 机器人技能响应处理器
 */
@Component
@MessageHandler(name = "SkillResponseHandler", serverTypes = MessageHandler.ServerType.ROBOT_CLIENT)
public class SkillResponseHandler implements SimpleMessageHandler {
    
    private static final Logger log = LoggerFactory.getLogger(SkillResponseHandler.class);
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        log.debug("Robot received skill response: {}", message);
        // 处理技能响应逻辑
    }
    
    @Override
    public int getMessageId() {
        return 1004;
    }
    
    @Override
    public String getName() {
        return "SkillResponseHandler";
    }
    
    @Override
    public MessageDeserializer<Object> getDeserializer() {
        return null; // 使用默认反序列化器
    }
    
    @Override
    public Logger getLogger() {
        return log;
    }
}