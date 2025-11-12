package com.gzc.just.play.last.war.gate.ss;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.gstoss.*;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * GateServer处理来自SceneServer的消�?
 */
@Slf4j
public class SceneServerHandler extends SimpleChannelInboundHandler<Message> {
    private static final Logger logger = LoggerFactory.getLogger(SceneServerHandler.class);
    
    private final SceneServerInfo serverInfo;
    private final SceneServerManager manager;
    
    public SceneServerHandler(SceneServerInfo serverInfo, SceneServerManager manager) {
        this.serverInfo = serverInfo;
        this.manager = manager;
    }
    
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        logger.info("SceneServer connected: {}", ctx.channel().remoteAddress());
    }
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message message) throws Exception {
        logger.debug("Received message from SceneServer: messageId={}, length={}", 
                  message.getMessageId(), message.getLength());
        
        // 反序列化消息
        Object msgObj = SS2GSMessageSerializer.deserialize(message.getMessageId(), message.getBody());
        if (msgObj == null) {
            logger.error("Failed to deserialize message from SceneServer: messageId={}", message.getMessageId());
            return;
        }
        
        // 处理不同类型的消�?
        if (msgObj instanceof SS2GSAskRegisterRet) {
            handleRegisterResponse((SS2GSAskRegisterRet) msgObj);
        } else if (msgObj instanceof SS2GSAskPingRet) {
            handlePingResponse((SS2GSAskPingRet) msgObj);
        } else if (msgObj instanceof SS2GSOrderPostToGC) {
            handlePostToGC((SS2GSOrderPostToGC) msgObj);
        } else if (msgObj instanceof SS2GSOrderKickoutGC) {
            handleKickoutGC((SS2GSOrderKickoutGC) msgObj);
        } else {
            logger.warn("Unknown message type from SceneServer: {}", msgObj.getClass().getSimpleName());
        }
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        logger.error("SceneServer channel exception", cause);
        ctx.close();
    }
    
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        logger.info("SceneServer disconnected: {}", ctx.channel().remoteAddress());
        serverInfo.setConnected(false);
        manager.onSceneServerDisconnected(serverInfo);
    }
    
    /**
     * 处理注册响应
     */
    private void handleRegisterResponse(SS2GSAskRegisterRet response) {
        logger.info("Received register response from SceneServer: state={}", response.getState());
        
        if (response.getState() == 0) {
            // 注册成功
            serverInfo.setConnected(true);
            manager.onSceneServerRegistered(serverInfo);
        } else {
            // 注册失败
            logger.error("SceneServer register failed with state: {}", response.getState());
            serverInfo.setConnected(false);
        }
    }
    
    /**
     * 处理心跳响应
     */
    private void handlePingResponse(SS2GSAskPingRet response) {
        logger.debug("Received ping response from SceneServer: timestamp={}", response.getTimestamp());
        serverInfo.updatePingTime();
    }
    
    /**
     * 处理转发到客户端的消�?
     */
    private void handlePostToGC(SS2GSOrderPostToGC order) {
        logger.info("Received message to forward to clients: msgId={}, clientCount={}", 
                 order.getOtherMessageId(), order.getUserNetInfoList().size());
        
        // 这里应该调用GateServer的消息发送功能，将消息转发到指定的客户端
        // 目前先打印日�?
        manager.onForwardToClients(order);
    }
    
    /**
     * 处理踢出客户端的请求
     */
    private void handleKickoutGC(SS2GSOrderKickoutGC order) {
        logger.info("Received kickout client request: gateClientId={}", order.getGateClientId());
        
        // 这里应该调用GateServer的踢出客户端功能
        // 目前先打印日�?
        manager.onKickoutClient(order.getGateClientId());
    }
}
