package com.gzc.just.play.last.war.common.handler;

import java.util.function.LongConsumer;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 会话启动命令：owner 线程内生成会话 ID 后经窄回调发布不可变 long 值。 */
public class StartSessionCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final ChannelHandlerContext ctx;

    private final LongConsumer observer;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param ctx 入站连接上下文
     * @param observer 会话 ID 回调
     */
    public StartSessionCommand(ServerFrameworkStateSink sink, ChannelHandlerContext ctx,
        LongConsumer observer) {
        this.sink = sink;
        this.ctx = ctx;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.startSessionInOwnerThread(ctx));
    }
}
