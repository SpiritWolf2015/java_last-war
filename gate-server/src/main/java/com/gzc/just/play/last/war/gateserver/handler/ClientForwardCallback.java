package com.gzc.just.play.last.war.gateserver.handler;

import java.util.function.Consumer;

import io.netty.channel.ChannelHandlerContext;

/** 连接上下文查询的具名回调：把转发动作接到命令通道 owner 线程发布的快照上。 */
public class ClientForwardCallback implements Consumer<ChannelHandlerContext> {

    private final ClientForwardSink sink;

    private final long clientNetId;

    private final int otherMsgId;

    private final byte[] payload;

    /**
     * @param sink 转发动作窄接口
     * @param clientNetId 客户端 nsid
     * @param otherMsgId 转发消息 ID
     * @param payload 原始二进制载荷
     */
    public ClientForwardCallback(ClientForwardSink sink, long clientNetId, int otherMsgId, byte[] payload) {
        this.sink = sink;
        this.clientNetId = clientNetId;
        this.otherMsgId = otherMsgId;
        this.payload = payload;
    }

    @Override
    public void accept(ChannelHandlerContext clientCtx) {
        sink.forward(clientNetId, clientCtx, otherMsgId, payload);
    }
}
