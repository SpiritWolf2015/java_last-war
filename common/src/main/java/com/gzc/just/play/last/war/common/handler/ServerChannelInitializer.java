package com.gzc.just.play.last.war.common.handler;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;

import com.gzc.just.play.last.war.common.net.NetUtils;

/** 服务器通道初始化器：装配编解码器与业务处理器。 */
public class ServerChannelInitializer extends ChannelInitializer<SocketChannel> {
    private final VirtualThreadNettyServer host;

    public ServerChannelInitializer(VirtualThreadNettyServer host) {
        this.host = host;
    }

    @Override
    protected void initChannel(SocketChannel ch) throws Exception {
        ChannelPipeline pipeline = ch.pipeline();
        NetUtils.addNettyCodec(pipeline);
        pipeline.addLast("handler", new ServerChannelHandler(host));
    }
}
