package com.gzc.just.play.last.war.common.handler;

import io.netty.channel.ChannelHandlerContext;

/**
 * 入站消息处理器注册与分发窄接口：框架层只依赖本接口，SHALL NOT 直接持有跨契约族实现类。
 */
public interface InboundHandlerRegistry extends InboundHandlerLookup {

    /** 注册消息处理器。 */
    void registerHandler(SimpleMessageHandler handler);

    /** 处理消息（SERVER 命名空间，兼容旧调用）。 */
    void processMessage(int messageId, byte[] messageData, ChannelHandlerContext ctx);
}
