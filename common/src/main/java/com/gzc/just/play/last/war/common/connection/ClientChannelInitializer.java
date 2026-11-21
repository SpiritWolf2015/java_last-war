package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;

/** 服务器间客户端通道初始化器：装配帧编解码器与连接处理器。 */
public class ClientChannelInitializer extends ChannelInitializer<SocketChannel> {
    private final ServerConnectionManager host;

    private final ConnectionServerType serverType;

    public ClientChannelInitializer(ServerConnectionManager host, ConnectionServerType serverType) {
        this.host = host;
        this.serverType = serverType;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        ch.pipeline()
            .addLast("frameDecoder", new ServerToServerMessageDecoder())
            .addLast("frameEncoder", new ServerToServerMessageEncoder())
            .addLast("handler", new ServerConnectionHandler(host, serverType));
    }
}
