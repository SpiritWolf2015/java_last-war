package com.gzc.just.play.last.war.robot.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Robot Ping Response Handler
 * 处理机器人Ping响应相关的消息
 */
@Component
public class RobotPingRetHandler extends SimpleChannelInboundHandler {
    private static final Logger logger = LoggerFactory.getLogger(RobotPingRetHandler.class);
    
    private long lastPingTime = 0;

    @Override
    protected void handleMessage(Object message, ChannelHandlerContext ctx) throws Exception {
        if (message instanceof String) {
            String msg = (String) message;
            
            if ("PONG".equals(msg)) {
                long latency = System.currentTimeMillis() - lastPingTime;
                logger.debug("Received PONG, latency: {}ms", latency);
            } else if ("PING_TIMEOUT".equals(msg)) {
                logger.warn("Ping timeout received");
                // Schedule another ping
                try {
                    schedulePing(ctx);
                } catch (Exception e) {
                    logger.error("Error scheduling ping", e);
                }
            } else {
                logger.debug("Received unknown ping message: {}", msg);
            }
        }
    }
    
    private void schedulePing(ChannelHandlerContext ctx) {
        ctx.executor().schedule(() -> {
            if (ctx.channel().isActive()) {
                lastPingTime = System.currentTimeMillis();
                ctx.writeAndFlush("PING");
            }
        }, 10, TimeUnit.SECONDS);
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