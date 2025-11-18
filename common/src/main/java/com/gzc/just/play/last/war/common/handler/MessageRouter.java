package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.message.MessageContext;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 消息路由器
 * 负责根据消息ID将消息分发到对应的处理器
 */
public class MessageRouter {
    private static final Logger logger = LoggerFactory.getLogger(MessageRouter.class);
    
    // 消息ID到处理器的映射
    private final Map<Integer, MessageHandler<?>> handlers = new ConcurrentHashMap<>();
    
    // 消息序列化器
    private final MessageSerializer messageSerializer;
    
    public MessageRouter(MessageSerializer messageSerializer) {
        this.messageSerializer = messageSerializer;
    }
    
    /**
     * 注册消息处理器
     * @param handler 消息处理器
     * @param <T> 消息类型
     */
    public <T> void registerHandler(MessageHandler<T> handler) {
        handlers.put(handler.getMessageId(), handler);
        logger.info("Registered message handler: {} for message ID: {}", 
                   handler.getName(), handler.getMessageId());
    }
    
    /**
     * 处理接收到的消息
     * @param ctx Netty通道上下文
     * @param messageId 消息ID
     * @param bytes 消息字节数据
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void handleMessage(ChannelHandlerContext ctx, int messageId, byte[] bytes) {
        try {
            // 查找对应的处理器
            MessageHandler<?> handler = handlers.get(messageId);
            if (handler == null) {
                logger.warn("No handler found for message ID: {}", messageId);
                return;
            }
            
            // 反序列化消息
            Object message = messageSerializer.deserializeFromBytes(bytes, messageId);
            if (message == null) {
                logger.error("Failed to deserialize message with ID: {}", messageId);
                return;
            }
            
            // 创建消息上下文
            MessageContext context = new MessageContext<>(
                message, ctx, messageId, bytes);
            
            // 处理消息
            handler.handle(context);
            
        } catch (Exception e) {
            logger.error("Error handling message with ID: {}", messageId, e);
        }
    }
    
    /**
     * 获取已注册的处理器数量
     */
    public int getHandlerCount() {
        return handlers.size();
    }
    
    /**
     * 检查是否有指定ID的处理器
     */
    public boolean hasHandler(int messageId) {
        return handlers.containsKey(messageId);
    }
}