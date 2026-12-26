package com.gzc.just.play.last.war.common.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 活跃连接登记命令：把连接建立回调线程上的写收口到框架状态 owner 线程。 */
public class RegisterConnectionCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final long sessionId;

    private final ChannelHandlerContext ctx;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param sessionId 会话 ID
     * @param ctx 入站连接上下文
     */
    public RegisterConnectionCommand(ServerFrameworkStateSink sink, long sessionId,
        ChannelHandlerContext ctx) {
        this.sink = sink;
        this.sessionId = sessionId;
        this.ctx = ctx;
    }

    @Override
    public void execute() {
        sink.registerConnectionInOwnerThread(sessionId, ctx);
    }
}
