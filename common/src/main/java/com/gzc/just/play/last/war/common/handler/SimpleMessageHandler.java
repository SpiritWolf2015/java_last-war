package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;

/**
 * 简化的消息处理器接口
 * 不使用泛型，直接处理Object类型消息
 */
public interface SimpleMessageHandler {
    
    /**
     * 处理消息
     * @param message 消息对象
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
     * 获取处理器名称，用于日志和调试
     * @return 处理器名称
     */
    String getName();
    
    /**
     * 获取消息反序列化器
     * @return 消息反序列化器
     */
    MessageDeserializer<Object> getDeserializer();
    
    /**
     * 获取日志记录器
     * @return 日志记录器
     */
    Logger getLogger();
}