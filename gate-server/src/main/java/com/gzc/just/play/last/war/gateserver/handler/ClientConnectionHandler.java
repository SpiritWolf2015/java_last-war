package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.handler.SimpleMessageRouter;
import com.gzc.just.play.last.war.gateserver.handler.SimpleLoginHandler;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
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
    private final SimpleMessageRouter messageRouter;
    
    public ClientConnectionHandler() {
        this.authenticatedClients = new ConcurrentHashMap<>();
        this.sessionIdGenerator = new AtomicLong(1000);
        this.messageSerializer = SerializerFactory.getSerializer();
        this.messageRouter = new SimpleMessageRouter(messageSerializer);
        
        // 注册消息处理器
        messageRouter.registerHandler(new SimpleLoginHandler());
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
        
        // 使用消息路由器处理消息
        messageRouter.handleMessage(ctx, messageId, bytes);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        logger.info("Client connected: {}", ctx.channel().remoteAddress());
        
        // Generate a session ID for this client
        long sessionId = sessionIdGenerator.incrementAndGet();
        ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
        
        logger.info("Generated session ID: {} for client: {}", sessionId, ctx.channel().remoteAddress());
        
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
        }
        
        super.channelInactive(ctx);
    }
    
    
    
    /**
     * Create a battle response.
     */
    private Message createBattleResponse(Message request) {
        // Simple battle response
        String responseText = "Battle request received";
        return new Message(MessageConstants.GS_LOGIN_RESP, responseText.getBytes());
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