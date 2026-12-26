package com.gzc.just.play.last.war.common.handler;

import java.util.function.LongConsumer;

import io.netty.channel.ChannelHandlerContext;

/** 会话 ID 发布的具名回调：命令通道 owner 线程内回调 Netty 服务器的连接建立动作。 */
public class ConnectionActiveCallback implements LongConsumer {

    private final VirtualThreadNettyServer server;

    private final ChannelHandlerContext ctx;

    /**
     * @param server Netty 服务器宿主
     * @param ctx 入站连接上下文
     */
    public ConnectionActiveCallback(VirtualThreadNettyServer server, ChannelHandlerContext ctx) {
        this.server = server;
        this.ctx = ctx;
    }

    @Override
    public void accept(long sessionId) {
        server.onSessionStarted(ctx, sessionId);
    }
}
