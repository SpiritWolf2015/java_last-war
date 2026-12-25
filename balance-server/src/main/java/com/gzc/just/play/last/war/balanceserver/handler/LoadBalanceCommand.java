package com.gzc.just.play.last.war.balanceserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * LoadBalance 命令：把连接线程的动作链投递到进程全局 actor 线程执行。
 */
public class LoadBalanceCommand implements ProcessGlobalCommand {

    private final LoadBalanceOwnerSink sink;

    private final Object message;

    private final ChannelHandlerContext ctx;

    public LoadBalanceCommand(LoadBalanceOwnerSink sink, Object message, ChannelHandlerContext ctx) {
        this.sink = sink;
        this.message = message;
        this.ctx = ctx;
    }

    @Override
    public void execute() throws Exception {
        sink.handleLoadBalanceInOwnerThread(message, ctx);
    }
}
