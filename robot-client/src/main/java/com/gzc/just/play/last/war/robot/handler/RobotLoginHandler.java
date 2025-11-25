package com.gzc.just.play.last.war.robot.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Robot Login Handler
 * 处理机器人登录相关的消息
 */
@Component
public class RobotLoginHandler extends SimpleChannelInboundHandler {
    private static final Logger logger = LoggerFactory.getLogger(RobotLoginHandler.class);

    @Override
    protected void handleMessage(Object message, ChannelHandlerContext ctx) throws Exception {
        if (message instanceof String) {
            String msg = (String) message;
            
            if ("LOGIN_SUCCESS".equals(msg)) {
                logger.info("Robot login successful");
            } else if ("LOGIN_FAILED".equals(msg)) {
                logger.error("Robot login failed");
                // Schedule reconnection attempt
                scheduleReconnect(ctx);
            } else {
                logger.debug("Received unknown login message: {}", msg);
            }
        }
    }
    
    private void scheduleReconnect(ChannelHandlerContext ctx) {
        ctx.executor().schedule(() -> {
            if (ctx.channel().isActive()) {
                ctx.writeAndFlush("RECONNECT");
            }
        }, 5, TimeUnit.SECONDS);
    }
    
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        try {
            handleMessage(msg, ctx);
        } catch (Exception e) {
            logger.error("Error handling message", e);
        }
    }
}