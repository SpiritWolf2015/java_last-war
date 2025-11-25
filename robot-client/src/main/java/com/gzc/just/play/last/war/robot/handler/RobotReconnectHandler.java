package com.gzc.just.play.last.war.robot.handler;

import io.netty.channel.ChannelHandlerContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Robot Reconnect Handler
 * 处理机器人重连相关的消息
 */
@Component
public class RobotReconnectHandler extends SimpleChannelInboundHandler {
    private static final Logger logger = LoggerFactory.getLogger(RobotReconnectHandler.class);
    private int reconnectAttempts = 0;
    private static final int MAX_RECONNECT_ATTEMPTS = 5;

    @Override
    protected void handleMessage(Object message, ChannelHandlerContext ctx) throws Exception {
        if (message instanceof String) {
            String messageStr = (String) message;
            
            if ("RECONNECT_SUCCESS".equals(messageStr)) {
                reconnectAttempts = 0;
                logger.info("Reconnection successful");
                // Resume normal operation
                schedulePing(ctx);
            } else if ("RECONNECT_FAILED".equals(messageStr)) {
                reconnectAttempts++;
                logger.warn("Reconnection failed, attempts: {}/{}", reconnectAttempts, MAX_RECONNECT_ATTEMPTS);
                
                if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
                    logger.error("Maximum reconnection attempts reached, stopping robot");
                    ctx.close();
                } else {
                    // Schedule another reconnection attempt with backoff
                    scheduleReconnect(ctx);
                }
            } else if ("CONNECTION_LOST".equals(messageStr)) {
                logger.warn("Connection lost to server");
                scheduleReconnect(ctx);
            } else {
                logger.debug("Received unknown reconnect message: {}", messageStr);
            }
        }
    }
    
    private void scheduleReconnect(ChannelHandlerContext ctx) {
        // Exponential backoff based on attempt count
        int delay = Math.min(5 * (int) Math.pow(2, reconnectAttempts), 60);
        
        ctx.executor().schedule(() -> {
            if (ctx.channel().isActive()) {
                ctx.writeAndFlush("RECONNECT");
                logger.info("Scheduled reconnection attempt in {} seconds", delay);
            }
        }, delay, TimeUnit.SECONDS);
    }
    
    private void schedulePing(ChannelHandlerContext ctx) {
        ctx.executor().schedule(() -> {
            if (ctx.channel().isActive()) {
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