package com.gzc.just.play.last.war.robotclient.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 机器人技能响应处理器
 */
@MessageHandler(name = "SkillResponseHandler", serverTypes = ServerType.ROBOT_CLIENT,
    peer = MessagePeer.GS)
public class SkillResponseHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SkillResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        LOGGER.debug("Robot received skill response: {}", message);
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
    public Logger getLogger() {
        return LOGGER;
    }
}
