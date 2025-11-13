package com.gzc.just.play.last.war.scene.gs;

import com.gzc.just.play.last.war.common.message.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.gzc.just.play.last.war.common.message.gstoss.*;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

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

        Object msgObj = com.gzc.just.play.last.war.common.message.gstoss.GS2SSMessageSerializer
            .deserialize(message.getMessageId(), message.getBody());
        if (msgObj == null) {
            log.error("Failed to deserialize message from GateServer: messageId={}", message.getMessageId());
            return;
        }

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

    private void handleRegisterRequest(ChannelHandlerContext ctx, GS2SSAskRegister request) {
        log.info("Received register request from GateServer: gsId={}, password={}", 
                 request.getGsId(), request.getPassword());

        String expectedPassword = "test_password"; 
        boolean validPassword = expectedPassword.equals(request.getPassword());

        SS2GSAskRegisterRet response = new SS2GSAskRegisterRet();
        response.setState(validPassword ? 0 : 1); 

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

        manager.sendToGateServer(ctx.channel(), response.getMessageId(), response);
    }

    private void handlePingRequest(ChannelHandlerContext ctx, GS2SSAskPing request) {
        log.debug("Received ping request from GateServer: timestamp={}", request.getTimestamp());

        gateServerInfo.updatePingTime();

        SS2GSAskPingRet response = new SS2GSAskPingRet();
        response.setTimestamp(request.getTimestamp());

        manager.sendToGateServer(ctx.channel(), response.getMessageId(), response);
    }

    private void handleReportGCMsg(GS2SSReportGCMsg report) {
        log.info("Received client message: sessionId={}, messageId={}", 
                 report.getSessionId(), report.getOtherMessageId());

        manager.onClientMessage(report.getSessionId(), report.getOtherMessageId(), report.getMessage());
    }
}
