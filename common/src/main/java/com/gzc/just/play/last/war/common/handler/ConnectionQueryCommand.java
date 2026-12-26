package com.gzc.just.play.last.war.common.handler;

import java.util.function.Consumer;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接上下文查询命令：owner 线程内读取后经窄回调发布不可变引用。 */
public class ConnectionQueryCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final long sessionId;

    private final Consumer<ChannelHandlerContext> observer;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param sessionId 会话 ID
     * @param observer 连接上下文回调
     */
    public ConnectionQueryCommand(ServerFrameworkStateSink sink, long sessionId,
        Consumer<ChannelHandlerContext> observer) {
        this.sink = sink;
        this.sessionId = sessionId;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.connectionInOwnerThread(sessionId));
    }
}
