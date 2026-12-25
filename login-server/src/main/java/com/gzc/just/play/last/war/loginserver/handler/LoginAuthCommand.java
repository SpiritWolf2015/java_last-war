package com.gzc.just.play.last.war.loginserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 登录服认证命令：把连接线程的动作链投递到进程全局 actor 线程执行。
 */
public class LoginAuthCommand implements ProcessGlobalCommand {

    private final LoginAuthOwnerSink sink;

    private final Object message;

    private final ChannelHandlerContext ctx;

    public LoginAuthCommand(LoginAuthOwnerSink sink, Object message, ChannelHandlerContext ctx) {
        this.sink = sink;
        this.message = message;
        this.ctx = ctx;
    }

    @Override
    public void execute() throws Exception {
        sink.handleInOwnerThread(message, ctx);
    }
}
