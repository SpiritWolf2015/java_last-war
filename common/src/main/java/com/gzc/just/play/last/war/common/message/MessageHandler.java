package com.gzc.just.play.last.war.common.message;

import io.netty.channel.ChannelHandlerContext;

/**
 * 消息处理器接口
 */
public interface MessageHandler<T> {
    /**
     * 处理消息
     * @param message 消息对象
     * @param ctx 通道上下文
     */
    void handle(T message, ChannelHandlerContext ctx);
    
    /**
     * 获取消息ID
     * @return 消息ID
     */
    int getMessageId();
    
    /**
     * 获取处理器名称
     * @return 处理器名称
     */
    String getName();
    
    /**
     * 获取消息反序列化器
     * @return 反序列化器
     */
    MessageDeserializer<T> getDeserializer();
    
    /**
     * 获取日志记录器
     * @return 日志记录器
     */
    org.slf4j.Logger getLogger();
}