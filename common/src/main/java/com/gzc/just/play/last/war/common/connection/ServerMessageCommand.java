package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 入站服务器间消息命令：把 Netty 入站线程上的读写收口到连接状态 owner 线程。 */
public class ServerMessageCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ChannelHandlerContext ctx;

    private final ConnectionServerType serverType;

    private final ServerMessage serverMessage;

    /** 构造命令。 */
    public ServerMessageCommand(ServerConnectionStateSink sink,
        ChannelHandlerContext ctx,
        ConnectionServerType serverType,
        ServerMessage serverMessage) {
        this.sink = sink;
        this.ctx = ctx;
        this.serverType = serverType;
        this.serverMessage = serverMessage;
    }

    @Override
    public void execute() {
        sink.handleServerMessageInOwnerThread(ctx, serverType, serverMessage);
    }
}
