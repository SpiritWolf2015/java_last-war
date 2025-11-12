package com.gzc.just.play.last.war.scene.gs;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.gstoss.*;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

/**
 * SceneServer处理来自GateServer的消息
 */
@Slf4j
public class GateServerHandler extends SimpleChannelInboundHandler<Message> {
    
    private final GateServerInfo gateServerInfo;
    private final GateServerManager manager;
    
    public GateServerHandler(GateServerInfo gateServerInfo, GateServerManager manager) {
        this.gateServerInfo = gateServerInfo;
        this.manager = manager;
    }
    
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        log.info("GateServer connected: {}", ctx.channel().remoteAddress());
        gateServerInfo.setChannel(ctx.channel());
        gateServerInfo.updatePingTime();
    }
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message message) throws Exception {
        log.debug("Received message from GateServer: messageId={}, length={}", 
                  message.getMessageId(), message.getLength());
        
        // 反序列化消息
        Object msgObj = com.gzc.just.play.last.war.common.message.gstoss.GS2SSMessageSerializer
            .deserialize(message.getMessageId(), message.getBody());
        if (msgObj == null) {
            log.error("Failed to deserialize message from GateServer: messageId={}", message.getMessageId());
            return;
        }
        
        // 处理不同类型的消息
        if (msgObj instanceof GS2SSAskRegister) {
            handleRegisterRequest(ctx, (GS2SSAskRegister) msgObj);
        } else if (msgObj instanceof GS2SSAskPing) {
            handlePingRequest(ctx, (GS2SSAskPing) msgObj);
        } else if (msgObj instanceof GS2SSReportGCMsg) {
            handleReportGCMsg((GS2SSReportGCMsg) msgObj);
        } else {
            log.warn("Unknown message type from GateServer: {}", msgObj.getClass().getSimpleName());
        }
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("GateServer channel exception", cause);
        ctx.close();
    }
    
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        log.info("GateServer disconnected: {}", ctx.channel().remoteAddress());
        manager.onGateServerDisconnected(gateServerInfo);
    }
    
    /**
     * 处理注册请求
     */
    private void handleRegisterRequest(ChannelHandlerContext ctx, GS2SSAskRegister request) {
        log.info("Received register request from GateServer: gsId={}, password={}", 
                 request.getGsId(), request.getPassword());
        
        // 验证密码
        String expectedPassword = "test_password"; // 从配置中获取
        boolean validPassword = expectedPassword.equals(request.getPassword());
        
        // 返回注册结果
        SS2GSAskRegisterRet response = new SS2GSAskRegisterRet();
        response.setState(validPassword ? 0 : 1); // 0表示成功，非0表示失败
        
        if (validPassword) {
            gateServerInfo.setServerId(request.getGsId());
            gateServerInfo.setPassword(request.getPassword());
            gateServerInfo.setAuthenticated(true);
            
            log.info("GateServer authentication successful: gsId={}", request.getGsId());
            manager.onGateServerAuthenticated(gateServerInfo);
        } else {
            log.error("GateServer authentication failed: gsId={}, password={}", 
                      request.getGsId(), request.getPassword());
        }
        
        // 发送响应
        manager.sendToGateServer(ctx.channel(), response.getMessageId(), response);
    }
    
    /**
     * 处理心跳请求
     */
    private void handlePingRequest(ChannelHandlerContext ctx, GS2SSAskPing request) {
        log.debug("Received ping request from GateServer: timestamp={}", request.getTimestamp());
        
        // 更新心跳时间
        gateServerInfo.updatePingTime();
        
        // 返回心跳响应
        SS2GSAskPingRet response = new SS2GSAskPingRet();
        response.setTimestamp(request.getTimestamp());
        
        // 发送响应
        manager.sendToGateServer(ctx.channel(), response.getMessageId(), response);
    }
    
    /**
     * 处理客户端消息
     */
    private void handleReportGCMsg(GS2SSReportGCMsg report) {
        log.info("Received client message: sessionId={}, messageId={}", 
                 report.getSessionId(), report.getOtherMessageId());
        
        // 这里应该调用SceneServer的游戏逻辑处理模块
        // 目前先打印日志
        manager.onClientMessage(report.getSessionId(), report.getOtherMessageId(), report.getMessage());
    }
}