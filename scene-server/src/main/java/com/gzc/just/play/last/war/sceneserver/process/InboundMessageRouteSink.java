package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

/**
 * 入站消息路由的进程级窄接口：命令只依赖本接口，SHALL NOT 直接依赖上层 service 契约。
 */
public interface InboundMessageRouteSink {

    /**
     * 在进程全局 actor 线程内执行入站消息路由。
     *
     * @param battleId 战斗 ID
     * @param userId 用户 ID
     * @param messageId 消息 ID
     * @param messageBytes 原始消息字节
     * @param ctx Netty 连接上下文
     * @return 是否投递成功
     */
    boolean routeInboundMessageInOwnerThread(Long battleId, Long userId, Integer messageId,
        byte[] messageBytes, ChannelHandlerContext ctx);

    /**
     * 在进程全局 actor 线程内按用户反查战斗后路由。
     *
     * @param userId 用户 ID
     * @param messageId 消息 ID
     * @param messageBytes 原始消息字节
     * @param ctx Netty 连接上下文
     * @return 是否投递成功
     */
    boolean routePlayerMessageInOwnerThread(Long userId, Integer messageId, byte[] messageBytes,
        ChannelHandlerContext ctx);
}
