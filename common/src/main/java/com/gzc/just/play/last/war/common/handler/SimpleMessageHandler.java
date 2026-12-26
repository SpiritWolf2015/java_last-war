package com.gzc.just.play.last.war.common.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;

/**
 * 简化的消息处理器接口
 * 不使用泛型，直接处理Object类型消息
 *
 * 注意：反序列化由统一的@MessageDeserializer注解类处理，
 * Handler只负责业务逻辑，不再包含反序列化逻辑
 */
public interface SimpleMessageHandler {

    /**
     * 处理消息
     * @param message 消息对象（已反序列化）
     * @param ctx Netty通道上下文
     * @throws Exception 处理异常
     */
    void handle(Object message, ChannelHandlerContext ctx) throws Exception;

    /**
     * 获取支持的消息ID
     * @return 消息ID
     */
    int getMessageId();

    /**
     * 获取消息发送方（与 proto 文件的发送方前缀一一对应）。
     *
     * 默认 GS：服务器间消息多数来自 GateServer，漏标时会落到 GS 一侧，
     * 配合 {@code MessageHandlerManager} 的冲突检测更容易被发现。
     *
     * @return 发送方
     */
    default MessagePeer getMessagePeer() {
        return MessagePeer.GS;
    }

    /**
     * 获取处理器的跨线程投递方向（与 {@code getMessagePeer()} 的网络对端语义分离）。
     *
     * 默认 TCP_SESSION_TO_PROCESS：入站消息多数由每连接虚拟线程投递到进程全局 actor，
     * 漏标时配合 {@code MessageHandlerManager} 的冲突检测更容易被发现。
     *
     * @return 投递方向
     */
    default ThreadDispatchRoute getDispatchRoute() {
        return ThreadDispatchRoute.TCP_SESSION_TO_PROCESS;
    }

    /**
     * 获取处理器名称，用于日志和调试
     * @return 处理器名称
     */
    String getName();

    /**
     * 获取日志记录器
     * @return 日志记录器
     */
    Logger getLogger();
}
