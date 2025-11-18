package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadPerClientHandler;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializerFactory;
import com.gzc.just.play.last.war.common.serializer.SerializerFactory;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Handler for client connections.
 * Processes messages from Unity client and routes them to appropriate handlers.
 */
public class ClientConnectionHandler extends SimpleChannelInboundHandler<ByteBuf> {
    private static final Logger logger = LoggerFactory.getLogger(ClientConnectionHandler.class);
    
    private final ConcurrentHashMap<Long, ChannelHandlerContext> authenticatedClients;
    private final AtomicLong sessionIdGenerator;
    private final MessageSerializer messageSerializer;
    private final VirtualThreadPerClientHandler virtualThreadHandler;
    
    public ClientConnectionHandler() {
        this.authenticatedClients = new ConcurrentHashMap<>();
        this.sessionIdGenerator = new AtomicLong(1000);
        this.messageSerializer = SerializerFactory.getSerializer();
        
        // 创建基于每个客户端连接的虚拟线程处理器
        this.virtualThreadHandler = new VirtualThreadPerClientHandler();
        
        // 注册消息处理器
        virtualThreadHandler.registerHandler(new SimpleLoginHandler());
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) throws Exception {
        // LengthFieldBasedFrameDecoder已经处理了长度字段，这里直接读取消息ID
        int messageId = msg.readIntLE();
        logger.info("Received message from client: messageId={}", messageId);

        // 读取消息体
        int bodyLen = msg.readableBytes();
        byte[] bytes = new byte[bodyLen];
        msg.readBytes(bytes);
        
        // 获取客户端会话ID
        Long sessionId = ctx.channel().attr(ClientAttributes.SESSION_ID).get();
        if (sessionId == null) {
            logger.warn("No session ID found for client: {}", ctx.channel().remoteAddress());
            return;
        }
        
        // 使用虚拟线程处理器处理消息
        virtualThreadHandler.submitMessage(sessionId, messageId, bytes);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        logger.info("Client connected: {}", ctx.channel().remoteAddress());
        
        // Generate a session ID for this client
        long sessionId = sessionIdGenerator.incrementAndGet();
        ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
        
        // 为该客户端连接创建并启动一个专用的虚拟线程
        virtualThreadHandler.startClientSession(sessionId, ctx);
        
        logger.info("Generated session ID: {} and started virtual thread for client: {}", 
                   sessionId, ctx.channel().remoteAddress());
        
        super.channelActive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        logger.error("Client connection exception", cause);
        ctx.close();
    }
    
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        logger.info("Client disconnected: {}", ctx.channel().remoteAddress());
        
        // Remove from authenticated clients
        Long sessionId = ctx.channel().attr(ClientAttributes.SESSION_ID).get();
        if (sessionId != null) {
            authenticatedClients.remove(sessionId);
            
            // 停止该客户端对应的虚拟线程
            virtualThreadHandler.stopClientSession(sessionId);
        }
        
        super.channelInactive(ctx);
    }
    
    /**
     * 在连接关闭时停止所有虚拟线程
     * 优雅地关闭所有客户端会话
     */
    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) throws Exception {
        logger.info("Client connection handler removed, stopping all virtual threads");
        
        // 停止所有虚拟线程会话
        virtualThreadHandler.stopAllSessions();
        
        super.handlerRemoved(ctx);
    }

    /**
     * Client connection attributes.
     */
    public static class ClientAttributes {
        public static final io.netty.util.AttributeKey<Long> SESSION_ID = 
            io.netty.util.AttributeKey.valueOf("sessionId");
        public static final io.netty.util.AttributeKey<Long> USER_ID = 
            io.netty.util.AttributeKey.valueOf("userId");
        public static final io.netty.util.AttributeKey<String> USERNAME = 
            io.netty.util.AttributeKey.valueOf("username");
    }
}