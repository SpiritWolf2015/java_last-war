package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * GC 入站消息路由命令：在进程全局 actor 线程内查注册表并向战斗投递消息。
 *
 * <p>命令体内直接调用业务方法，SHALL NOT 再经命令通道绕行。
 */
public class RouteInboundBattleMessageCommand implements ProcessGlobalCommand {

    /** 承载路由逻辑的窄接口。 */
    private final InboundMessageRouteSink sink;

    /** 战斗 ID。 */
    private final Long battleId;

    /** 用户 ID。 */
    private final Long userId;

    /** 消息 ID。 */
    private final Integer messageId;

    /** 原始消息字节。 */
    private final byte[] messageBytes;

    /** Netty 连接上下文。 */
    private final ChannelHandlerContext ctx;

    /** 是否按用户反查战斗后路由。 */
    private final boolean routeByUser;

    public RouteInboundBattleMessageCommand(InboundMessageRouteSink sink, Long battleId, Long userId,
        Integer messageId, byte[] messageBytes, ChannelHandlerContext ctx, boolean routeByUser) {
        this.sink = sink;
        this.battleId = battleId;
        this.userId = userId;
        this.messageId = messageId;
        this.messageBytes = messageBytes;
        this.ctx = ctx;
        this.routeByUser = routeByUser;
    }

    @Override
    public void execute() {
        if (routeByUser) {
            sink.routePlayerMessageInOwnerThread(userId, messageId, messageBytes, ctx);
        } else {
            sink.routeInboundMessageInOwnerThread(battleId, userId, messageId, messageBytes, ctx);
        }
    }
}
