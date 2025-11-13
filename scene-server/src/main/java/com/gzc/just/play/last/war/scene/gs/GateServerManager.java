package com.gzc.just.play.last.war.scene.gs;

import com.gzc.just.play.last.war.common.message.gstoss.SS2GSOrderPostToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.netty.channel.Channel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * GateServerè¿æ¥ç®¡çå?
 */
@Component
public class GateServerManager {
    private static final Logger log = LoggerFactory.getLogger(GateServerManager.class);

    
    @Value("${scene.server.port:50001}")
    private int sceneServerPort;
    
    @Value("${scene.server.password:test_password}")
    private String sceneServerPassword;
    
    private final Map<Integer, GateServerInfo> gateServers = new HashMap<>();
    private final Map<Channel, GateServerInfo> channelToServerMap = new HashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    
    @PostConstruct
    public void init() {
        log.info("Initializing GateServer manager...");
        
        // å¯å¨è¿æ¥æ£æ¥ä»»å?
        scheduler.scheduleAtFixedRate(this::checkConnections, 30, 30, TimeUnit.SECONDS);
    }
    
    @PreDestroy
    public void destroy() {
        log.info("Shutting down GateServer manager...");
        
        scheduler.shutdown();
    }
    
    /**
     * æ·»å GateServerè¿æ¥
     */
    public void addGateServer(Channel channel, GateServerInfo serverInfo) {
        gateServers.put(serverInfo.getServerId(), serverInfo);
        channelToServerMap.put(channel, serverInfo);
        
        log.info("Added GateServer: id={}", serverInfo.getServerId());
    }
    
    /**
     * GateServerè®¤è¯æå
     */
    public void onGateServerAuthenticated(GateServerInfo serverInfo) {
        log.info("GateServer authenticated: id={}", serverInfo.getServerId());
        // å¯ä»¥å¨è¿éè¿è¡ä¸äºåå§åæä½
    }
    
    /**
     * GateServeræ­å¼è¿æ¥
     */
    public void onGateServerDisconnected(GateServerInfo serverInfo) {
        log.warn("GateServer disconnected: id={}", serverInfo.getServerId());
        
        // æ¸çè¿æ¥ä¿¡æ¯
        gateServers.remove(serverInfo.getServerId());
        channelToServerMap.remove(serverInfo.getChannel());
    }
    
    /**
     * å¤çå®¢æ·ç«¯æ¶æ?
     */
    public void onClientMessage(int sessionId, int messageId, String message) {
        log.info("Processing client message: sessionId={}, messageId={}", sessionId, messageId);
        
        // è¿éåºè¯¥è°ç¨SceneServerçæ¸¸æé»è¾å¤çæ¨¡å
        // ç®ååæå°æ¥å¿ï¼å¹¶åéä¸ä¸ªç®åçååº
        
        // ç¤ºä¾ï¼å°æ¶æ¯åæ ·è¿åç»å®¢æ·ç«¯
        String responseMessage = "Echo: " + message;
        
        SS2GSOrderPostToGC forwardMsg = new SS2GSOrderPostToGC();
        
        // åå»ºç¨æ·ç½ç»ä¿¡æ¯
        SS2GSOrderPostToGC.UserNetInfo userInfo = new SS2GSOrderPostToGC.UserNetInfo();
        userInfo.setGateServerId(1); // åè®¾åªæä¸ä¸ªGateServerï¼IDä¸?
        userInfo.setGateClientId(sessionId);
        
        forwardMsg.getUserNetInfoList().add(userInfo);
        forwardMsg.setOtherMessageId(messageId + 1000); // ååºæ¶æ¯ID = è¯·æ±æ¶æ¯ID + 1000
        forwardMsg.setMessage(responseMessage);
        
        // åéæ¶æ¯å°GateServer
        if (gateServers.isEmpty()) {
            log.warn("No available GateServer to forward message");
            return;
        }
        
        // è·åç¬¬ä¸ä¸ªå¯ç¨çGateServer
        GateServerInfo availableServer = gateServers.values().iterator().next();
        sendToGateServer(availableServer.getChannel(), forwardMsg.getMessageId(), forwardMsg);
    }
    
    /**
     * åéæ¶æ¯å°GateServer
     */
    public void sendToGateServer(Channel channel, int messageId, Object message) {
        if (channel == null || !channel.isActive()) {
            log.warn("GateServer channel not active, cannot send message: {}", messageId);
            return;
        }
        
        try {
            byte[] data = com.gzc.just.play.last.war.common.message.gstoss.SS2GSMessageSerializer
                .serialize(message);
            
            if (data == null) {
                log.error("Failed to serialize message: {}", messageId);
                return;
            }
            
            com.gzc.just.play.last.war.common.message.Message msg = 
                new com.gzc.just.play.last.war.common.message.Message(messageId, data);
            
            channel.writeAndFlush(msg).addListener(future -> {
                if (future.isSuccess()) {
                    log.debug("Message sent to GateServer: {}", messageId);
                } else {
                    log.error("Failed to send message to GateServer: {}", messageId, future.cause());
                }
            });
            
        } catch (Exception e) {
            log.error("Error sending message to GateServer: {}", messageId, e);
        }
    }
    
    /**
     * å¹¿æ­æ¶æ¯å°ææGateServer
     */
    public void broadcastToGateServers(int messageId, Object message) {
        for (GateServerInfo serverInfo : gateServers.values()) {
            if (serverInfo.getChannel() != null && serverInfo.getChannel().isActive()) {
                sendToGateServer(serverInfo.getChannel(), messageId, message);
            }
        }
    }
    
    /**
     * æ£æ¥è¿æ¥ç¶æ?
     */
    private void checkConnections() {
        long currentTime = System.currentTimeMillis();
        long timeoutMillis = 60000; // 60ç§è¶æ?
        
        for (GateServerInfo serverInfo : gateServers.values()) {
            if (serverInfo.getChannel() != null && serverInfo.getChannel().isActive()) {
                if (serverInfo.isTimeout(timeoutMillis)) {
                    log.warn("GateServer {} connection timeout, disconnecting...", 
                             serverInfo.getServerId());
                    serverInfo.getChannel().close();
                }
            }
        }
    }
    
    /**
     * æ ¹æ®ééè·åGateServerä¿¡æ¯
     */
    public GateServerInfo getGateServerByChannel(Channel channel) {
        return channelToServerMap.get(channel);
    }
    
    /**
     * è·åææGateServerä¿¡æ¯
     */
    public Map<Integer, GateServerInfo> getGateServers() {
        return new HashMap<>(gateServers);
    }
}
