package com.lastwar.loginserver.netty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import com.lastwar.loginserver.auth.AuthService;
import com.lastwar.loginserver.auth.SessionManager;
import com.lastwar.loginserver.message.*;
import com.lastwar.loginserver.message.LS2GSMessageId;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 简化版LoginServer的消息处理器
 */
@Component
@Slf4j
public class SimpleLoginServerHandler extends SimpleChannelInboundHandler<Message> {
    
    @Autowired
    private AuthService authService;
    
    @Autowired
    private SessionManager sessionManager;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
        log.info("Received message: {}", msg);
        
        switch (msg.getMessageId()) {
            case GS2LSMessageId.GS2LS_ASK_LOGIN:
                handleLoginRequest(ctx, msg);
                break;
                
            case GS2LSMessageId.GS2LS_ASK_VERIFY_SESSION:
                handleVerifySessionRequest(ctx, msg);
                break;
                
            case GS2LSMessageId.GS2LS_NOTIFY_LOGOUT:
                handleLogoutRequest(ctx, msg);
                break;
                
            case GS2LSMessageId.GS2LS_ASK_PING:
                handlePingRequest(ctx, msg);
                break;
                
            case GS2LSMessageId.GS2LS_ASK_REGISTER:
                handleRegisterRequest(ctx, msg);
                break;
                
            default:
                log.warn("Unknown message ID: {}", msg.getMessageId());
                break;
        }
    }
    
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        log.info("New connection established: {}", ctx.channel().remoteAddress());
        super.channelActive(ctx);
    }
    
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        log.info("Connection closed: {}", ctx.channel().remoteAddress());
        super.channelInactive(ctx);
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("Exception occurred in connection: {}", ctx.channel().remoteAddress(), cause);
        ctx.close();
    }
    
    /**
     * 处理登录请求
     */
    private void handleLoginRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            // 简化的登录处理
            LS2GSAskLoginRet response = new LS2GSAskLoginRet();
            response.setResult(0);
            response.setUserId(12345);
            response.setToken("mock-jwt-token-" + System.currentTimeMillis());
            response.setTimestamp(System.currentTimeMillis());
            
            // 简化的响应
            ctx.writeAndFlush(new Message(LS2GSMessageId.LS2GS_ASK_LOGIN_RET, 
                objectMapper.writeValueAsBytes(response)));
        } catch (Exception e) {
            log.error("Error handling login request", e);
        }
    }
    
    /**
     * 处理会话验证请求
     */
    private void handleVerifySessionRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            // 简化的会话验证
            LS2GSAskVerifySessionRet response = new LS2GSAskVerifySessionRet();
            response.setResult(0);
            response.setUserId(12345);
            response.setTimestamp(System.currentTimeMillis());
            
            ctx.writeAndFlush(new Message(LS2GSMessageId.LS2GS_ASK_VERIFY_SESSION_RET, 
                objectMapper.writeValueAsBytes(response)));
        } catch (Exception e) {
            log.error("Error handling verify session request", e);
        }
    }
    
    /**
     * 处理登出请求
     */
    private void handleLogoutRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            // 简化的登出处理
            ctx.writeAndFlush(new Message(LS2GSMessageId.LS2GS_NOTIFY_LOGOUT, new byte[0]));
        } catch (Exception e) {
            log.error("Error handling logout request", e);
        }
    }
    
    /**
     * 处理心跳请求
     */
    private void handlePingRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            // 简化的心跳响应
            ctx.writeAndFlush(new Message(LS2GSMessageId.LS2GS_ASK_PING_RET, new byte[0]));
        } catch (Exception e) {
            log.error("Error handling ping request", e);
        }
    }
    
    /**
     * 处理注册请求
     */
    private void handleRegisterRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            // 简化的注册处理
            LS2GSAskRegisterRet response = new LS2GSAskRegisterRet();
            response.setResult(0);
            response.setLoginServerId(1);
            response.setLoginServerIp("127.0.0.1");
            response.setLoginServerPort(30001);
            response.setHeartbeatInterval(30);
            response.setTimestamp(System.currentTimeMillis());
            
            ctx.writeAndFlush(new Message(LS2GSMessageId.LS2GS_ASK_REGISTER_RET, 
                objectMapper.writeValueAsBytes(response)));
        } catch (Exception e) {
            log.error("Error handling register request", e);
        }
    }
}