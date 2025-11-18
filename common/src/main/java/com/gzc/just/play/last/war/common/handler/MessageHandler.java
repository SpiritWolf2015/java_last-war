package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.message.MessageContext;
import io.netty.channel.ChannelHandlerContext;

/**
 * 消息处理器接口
 * 每种消息类型都应该有对应的处理器实现
 * @param <T> 消息类型
 */
public interface MessageHandler<T> {
    
    /**
     * 处理消息
     * @param context 消息上下文，包含消息、通道等信息
     * @throws Exception 处理异常
     */
    void handle(MessageContext<T> context) throws Exception;
    
    /**
     * 获取支持的消息类型
     * @return 消息类型Class对象
     */
    Class<T> getMessageType();
    
    /**
     * 获取支持的消息ID
     * @return 消息ID
     */
    int getMessageId();
    
    /**
     * 获取处理器名称，用于日志和调试
     * @return 处理器名称
     */
    String getName();
}