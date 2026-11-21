package com.gzc.just.play.last.war.robotclient.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 机器人移动响应处理器
 */
@MessageHandler(name = "MoveResponseHandler", serverTypes = ServerType.ROBOT_CLIENT,
    peer = MessagePeer.GS)
public class MoveResponseHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(MoveResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        LOGGER.debug("Robot received move response: {}", message);
        // 处理移动响应逻辑
    }

    @Override
    public int getMessageId() {
        return 1003;
    }

    @Override
    public String getName() {
        return "MoveResponseHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
