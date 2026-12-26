package com.gzc.just.play.last.war.gateserver.handler;

import java.util.function.Consumer;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 令牌校验结果的具名回调：命令通道 owner 线程内发布结果，SHALL NOT 用 lambda / 匿名类。
 */
public class LoginValidationCallback implements Consumer<Boolean> {

    private final SimpleLoginHandler handler;

    private final GCToCS.Login loginRequest;

    private final ChannelHandlerContext ctx;

    private final Long sessionId;

    /**
     * @param handler 登录处理器
     * @param loginRequest 原始登录请求
     * @param ctx 入站连接上下文
     * @param sessionId Netty 会话 ID
     */
    public LoginValidationCallback(SimpleLoginHandler handler, GCToCS.Login loginRequest,
        ChannelHandlerContext ctx, Long sessionId) {
        this.handler = handler;
        this.loginRequest = loginRequest;
        this.ctx = ctx;
        this.sessionId = sessionId;
    }

    @Override
    public void accept(Boolean ok) {
        handler.onValidationResult(loginRequest, ctx, sessionId, Boolean.TRUE.equals(ok));
    }
}
