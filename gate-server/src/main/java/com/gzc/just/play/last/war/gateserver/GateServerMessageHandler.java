package com.gzc.just.play.last.war.gateserver;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerMessageHandler;

/**
 * Gate 服务器间消息处理器：把原本的匿名内部类改写为具名顶层类，
 * 避免生成按序号编号的 Outer$N 内部类，满足 JVM 热更友好规范 H1。
 */
public class GateServerMessageHandler implements ServerMessageHandler {

    private final GateNettyServer server;

    /**
     * 构造处理器。
     *
     * @param server Gate Netty 服务器（承载处理器注册表与转发逻辑）
     */
    public GateServerMessageHandler(GateNettyServer server) {
        this.server = server;
    }

    @Override
    public boolean owns(ConnectionServerType sourceType, int messageId) {
        return server.ownsServerMessage(sourceType, messageId);
    }

    @Override
    public void handle(ConnectionServerType sourceType, int messageId,
        byte[] messageData, ChannelHandlerContext ctx) {
        server.handleServerMessage(sourceType, messageId, messageData, ctx);
    }
}
