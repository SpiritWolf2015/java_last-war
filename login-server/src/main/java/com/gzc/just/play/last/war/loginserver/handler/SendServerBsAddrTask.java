package com.gzc.just.play.last.war.loginserver.handler;

import io.netty.channel.ChannelHandlerContext;

/** 下发 BS 地址列表的异步任务：把 lambda 改写为具名 Runnable。 */
public class SendServerBsAddrTask implements Runnable {

    private final LoginMessageHandler handler;

    private final ChannelHandlerContext ctx;

    private final String username;

    /**
     * 构造任务。
     *
     * @param handler 登录处理器（承载下发逻辑与日志）
     * @param ctx 客户端连接上下文
     * @param username 登录用户名
     */
    public SendServerBsAddrTask(LoginMessageHandler handler, ChannelHandlerContext ctx, String username) {
        this.handler = handler;
        this.ctx = ctx;
        this.username = username;
    }

    @Override
    public void run() {
        handler.sendServerBSAddrSafely(ctx, username);
    }
}
