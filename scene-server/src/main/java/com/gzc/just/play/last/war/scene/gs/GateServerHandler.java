package com.gzc.just.play.last.war.scene.gs;

import com.gzc.just.play.last.war.common.message.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.gzc.just.play.last.war.common.message.gstoss.*;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
/**
 * SceneServerå¤çæ¥èªGateServerçæ¶æ?
 */
public class GateServerHandler extends SimpleChannelInboundHandler<Message> {
    private static final Logger log = LoggerFactory.getLogger(GateServerHandler.class);

    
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
        
        // ååºååæ¶æ¯
        Object msgObj = com.gzc.just.play.last.war.common.message.gstoss.GS2SSMessageSerializer
            .deserialize(message.getMessageId(), message.getBody());
        if (msgObj == null) {
            log.error("Failed to deserialize message from GateServer: messageId={}", message.getMessageId());
            return;
        }
        
        // å¤çä¸åç±»åçæ¶æ?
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
     * å¤çæ³¨åè¯·æ±
     */
    private void handleRegisterRequest(ChannelHandlerContext ctx, GS2SSAskRegister request) {
        log.info("Received register request from GateServer: gsId={}, password={}", 
                 request.getGsId(), request.getPassword());
        
        // éªè¯å¯ç 
        String expectedPassword = "test_password"; // ä»éç½®ä¸­è·å
        boolean validPassword = expectedPassword.equals(request.getPassword());
        
        // è¿åæ³¨åç»æ
        SS2GSAskRegisterRet response = new SS2GSAskRegisterRet();
        response.setState(validPassword ? 0 : 1); // 0è¡¨ç¤ºæåï¼é0è¡¨ç¤ºå¤±è´¥
        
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
        
        // åéååº?
        manager.sendToGateServer(ctx.channel(), response.getMessageId(), response);
    }
    
    /**
     * å¤çå¿è·³è¯·æ±
     */
    private void handlePingRequest(ChannelHandlerContext ctx, GS2SSAskPing request) {
        log.debug("Received ping request from GateServer: timestamp={}", request.getTimestamp());
        
        // æ´æ°å¿è·³æ¶é´
        gateServerInfo.updatePingTime();
        
        // è¿åå¿è·³ååº
        SS2GSAskPingRet response = new SS2GSAskPingRet();
        response.setTimestamp(request.getTimestamp());
        
        // åéååº?
        manager.sendToGateServer(ctx.channel(), response.getMessageId(), response);
    }
    
    /**
     * å¤çå®¢æ·ç«¯æ¶æ?
     */
    private void handleReportGCMsg(GS2SSReportGCMsg report) {
        log.info("Received client message: sessionId={}, messageId={}", 
                 report.getSessionId(), report.getOtherMessageId());
        
        // è¿éåºè¯¥è°ç¨SceneServerçæ¸¸æé»è¾å¤çæ¨¡å
        // ç®ååæå°æ¥å¿?
        manager.onClientMessage(report.getSessionId(), report.getOtherMessageId(), report.getMessage());
    }
}
