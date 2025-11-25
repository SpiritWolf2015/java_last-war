package com.gzc.just.play.last.war.robot.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Simple Channel Inbound Handler
 * 提供基本的通道入站处理功能
 */
public abstract class SimpleChannelInboundHandler extends ChannelInboundHandlerAdapter {
    protected final Logger logger;

    public SimpleChannelInboundHandler() {
        this.logger = LoggerFactory.getLogger(getClass());
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        handleMessage(msg, ctx);
    }

    /**
     * 处理消息的具体实现，由子类提供
     * @param message 消息对象
     * @param ctx Netty通道上下文
     * @throws Exception 处理异常
     */
    protected abstract void handleMessage(Object message, ChannelHandlerContext ctx) throws Exception;
}