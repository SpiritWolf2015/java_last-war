package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.ChannelHandlerContext;

/** 服务器间消息处理器接口。 */
public interface ServerMessageHandler {
    /**
     * 本服务器是否拥有这条消息——即本服务器的
     * {@link com.gzc.just.play.last.war.common.handler.MessageHandlerManager} 中
     * 存在 (发送方 namespace, msgId) 对应的 handler。
     *
     * 判定必须查注册表，SHALL NOT 依赖注册顺序或 msgId 硬编码白名单：
     * 不同 proto 命名空间的 msgId 数值段重叠，只有 (namespace, msgId) 二元组才是唯一键。
     */
    boolean owns(ConnectionServerType sourceType, int messageId);

    /** 处理一条已确认归属本服务器的服务器间消息。 */
    void handle(ConnectionServerType sourceType, int messageId, byte[] messageData,
        ChannelHandlerContext ctx);
}
