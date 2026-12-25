package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;

/**
 * 用户消息命令：把连接线程的动作链投递到中心服全局 actor 线程执行。
 */
public class UserMessageCommand implements Runnable {

    private final UserMessageOwnerSink sink;

    private final Long playerId;

    private final Object message;

    private final ChannelHandlerContext ctx;

    /** 构造用户消息命令。 */
    public UserMessageCommand(UserMessageOwnerSink sink, Long playerId, Object message,
        ChannelHandlerContext ctx) {
        this.sink = sink;
        this.playerId = playerId;
        this.message = message;
        this.ctx = ctx;
    }

    @Override
    public void run() {
        sink.handleInOwnerThread(playerId, message, ctx);
    }
}
