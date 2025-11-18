package com.gzc.just.play.last.war.common.message;

import io.netty.channel.ChannelHandlerContext;

/**
 * 消息上下文，封装消息和处理所需的环境信息
 * @param <T> 消息类型
 */
public class MessageContext<T> {
    private final T message;
    private final ChannelHandlerContext channelContext;
    private final int messageId;
    private final byte[] originalBytes;
    
    public MessageContext(T message, ChannelHandlerContext channelContext, int messageId, byte[] originalBytes) {
        this.message = message;
        this.channelContext = channelContext;
        this.messageId = messageId;
        this.originalBytes = originalBytes;
    }
    
    /**
     * 获取消息对象
     */
    public T getMessage() {
        return message;
    }
    
    /**
     * 获取Netty通道上下文
     */
    public ChannelHandlerContext getChannelContext() {
        return channelContext;
    }
    
    /**
     * 获取消息ID
     */
    public int getMessageId() {
        return messageId;
    }
    
    /**
     * 获取原始字节数据
     */
    public byte[] getOriginalBytes() {
        return originalBytes;
    }
}