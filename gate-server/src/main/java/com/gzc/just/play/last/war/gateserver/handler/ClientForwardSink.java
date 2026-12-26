package com.gzc.just.play.last.war.gateserver.handler;

import io.netty.channel.ChannelHandlerContext;

/** 客户端转发动作在连接查询回调线程内的窄接口。 */
public interface ClientForwardSink {

    /**
     * 按查询到的连接上下文转发消息或打印调试连接表。
     *
     * @param clientNetId 客户端 nsid
     * @param clientCtx 连接上下文，未找到时为 null
     * @param otherMsgId 转发消息 ID
     * @param payload 原始二进制载荷
     */
    void forward(long clientNetId, ChannelHandlerContext clientCtx, int otherMsgId, byte[] payload);
}
