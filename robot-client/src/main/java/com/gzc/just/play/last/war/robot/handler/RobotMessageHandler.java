package com.gzc.just.play.last.war.robot.handler;

import com.gzc.just.play.last.war.robot.serializer.RobotMessageDeserializerFactory;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Robot Message Handler
 * 处理机器人消息的接收和分发
 */
@Component
public class RobotMessageHandler extends ChannelInboundHandlerAdapter {
    private static final Logger logger = LoggerFactory.getLogger(RobotMessageHandler.class);
    
    private final RobotMessageDeserializerFactory deserializerFactory;
    private final RobotLoginHandler loginHandler;
    private final RobotPingRetHandler pingRetHandler;
    private final RobotAskRetHandler askRetHandler;
    private final RobotReconnectHandler reconnectHandler;
    
    public RobotMessageHandler(RobotMessageDeserializerFactory deserializerFactory,
                               RobotLoginHandler loginHandler,
                               RobotPingRetHandler pingRetHandler,
                               RobotAskRetHandler askRetHandler,
                               RobotReconnectHandler reconnectHandler) {
        this.deserializerFactory = deserializerFactory;
        this.loginHandler = loginHandler;
        this.pingRetHandler = pingRetHandler;
        this.askRetHandler = askRetHandler;
        this.reconnectHandler = reconnectHandler;
    }
    
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        // Convert msg to byte array if it's a ByteBuf
        byte[] bytes;
        if (msg instanceof ByteBuf) {
            ByteBuf byteBuf = (ByteBuf) msg;
            bytes = new byte[byteBuf.readableBytes()];
            byteBuf.readBytes(bytes);
        } else {
            // Handle other types of messages
            String messageStr = msg.toString();
            bytes = messageStr.getBytes(StandardCharsets.UTF_8);
        }
        
        // Deserialize message
        Object message = deserializerFactory.deserialize(bytes);
        
        if (message != null) {
            String messageStr = message.toString();
            logger.debug("Received message: {}", messageStr);
            
            // Route to appropriate handler based on message content
            if (messageStr.startsWith("LOGIN")) {
                loginHandler.handleMessage(message, ctx);
            } else if (messageStr.equals("PONG") || messageStr.equals("PING_TIMEOUT")) {
                pingRetHandler.handleMessage(message, ctx);
            } else if (messageStr.startsWith("ANSWER") || messageStr.startsWith("ASK_ERROR")) {
                askRetHandler.handleMessage(message, ctx);
            } else if (messageStr.startsWith("RECONNECT") || messageStr.equals("CONNECTION_LOST")) {
                reconnectHandler.handleMessage(message, ctx);
            } else {
                logger.warn("Unknown message type: {}", messageStr);
            }
        }
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        logger.error("Error in message handler", cause);
        ctx.close();
    }
}