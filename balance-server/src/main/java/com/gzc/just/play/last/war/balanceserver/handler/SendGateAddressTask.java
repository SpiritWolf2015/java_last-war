package com.gzc.just.play.last.war.balanceserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;

/**
 * 下发 Gate 地址的异步任务：把原本的 lambda 改写为具名顶层类，
 * 避免编译器生成 lambda$N 合成方法，满足 JVM 热更友好规范 H2。
 */
public class SendGateAddressTask implements Runnable {

    private final BalanceLoginHandler handler;

    private final ChannelHandlerContext ctx;

    private final GCToBS.OneClinetLogin loginMsg;

    private final String generatedToken;

    /**
     * 构造下发任务。
     *
     * @param handler 登录处理器（承载下发逻辑与日志）
     * @param ctx 客户端连接上下文
     * @param loginMsg 登录消息
     * @param generatedToken 已生成的 Gate 令牌
     */
    public SendGateAddressTask(BalanceLoginHandler handler, ChannelHandlerContext ctx,
        GCToBS.OneClinetLogin loginMsg, String generatedToken) {
        this.handler = handler;
        this.ctx = ctx;
        this.loginMsg = loginMsg;
        this.generatedToken = generatedToken;
    }

    @Override
    public void run() {
        handler.sendGateAddressSafely(ctx, loginMsg, generatedToken);
    }
}
