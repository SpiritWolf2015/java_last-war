package com.gzc.just.play.last.war.scene.gs;

import com.gzc.just.play.last.war.common.message.gstoss.SS2GSOrderPostToGC;
import io.netty.channel.Channel;
import lombok.extern.slf4j.Slf4j;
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
 * GateServer连接管理器
 */
@Slf4j
@Component
public class GateServerManager {
    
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
        
        // 启动连接检查任务
        scheduler.scheduleAtFixedRate(this::checkConnections, 30, 30, TimeUnit.SECONDS);
    }
    
    @PreDestroy
    public void destroy() {
        log.info("Shutting down GateServer manager...");
        
        scheduler.shutdown();
    }
    
    /**
     * 添加GateServer连接
     */
    public void addGateServer(Channel channel, GateServerInfo serverInfo) {
        gateServers.put(serverInfo.getServerId(), serverInfo);
        channelToServerMap.put(channel, serverInfo);
        
        log.info("Added GateServer: id={}", serverInfo.getServerId());
    }
    
    /**
     * GateServer认证成功
     */
    public void onGateServerAuthenticated(GateServerInfo serverInfo) {
        log.info("GateServer authenticated: id={}", serverInfo.getServerId());
        // 可以在这里进行一些初始化操作
    }
    
    /**
     * GateServer断开连接
     */
    public void onGateServerDisconnected(GateServerInfo serverInfo) {
        log.warn("GateServer disconnected: id={}", serverInfo.getServerId());
        
        // 清理连接信息
        gateServers.remove(serverInfo.getServerId());
        channelToServerMap.remove(serverInfo.getChannel());
    }
    
    /**
     * 处理客户端消息
     */
    public void onClientMessage(int sessionId, int messageId, String message) {
        log.info("Processing client message: sessionId={}, messageId={}", sessionId, messageId);
        
        // 这里应该调用SceneServer的游戏逻辑处理模块
        // 目前先打印日志，并发送一个简单的响应
        
        // 示例：将消息原样返回给客户端
        String responseMessage = "Echo: " + message;
        
        SS2GSOrderPostToGC forwardMsg = new SS2GSOrderPostToGC();
        
        // 创建用户网络信息
        SS2GSOrderPostToGC.UserNetInfo userInfo = new SS2GSOrderPostToGC.UserNetInfo();
        userInfo.setGateServerId(1); // 假设只有一个GateServer，ID为1
        userInfo.setGateClientId(sessionId);
        
        forwardMsg.getUserNetInfoList().add(userInfo);
        forwardMsg.setOtherMessageId(messageId + 1000); // 响应消息ID = 请求消息ID + 1000
        forwardMsg.setMessage(responseMessage);
        
        // 发送消息到GateServer
        if (gateServers.isEmpty()) {
            log.warn("No available GateServer to forward message");
            return;
        }
        
        // 获取第一个可用的GateServer
        GateServerInfo availableServer = gateServers.values().iterator().next();
        sendToGateServer(availableServer.getChannel(), forwardMsg.getMessageId(), forwardMsg);
    }
    
    /**
     * 发送消息到GateServer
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
     * 广播消息到所有GateServer
     */
    public void broadcastToGateServers(int messageId, Object message) {
        for (GateServerInfo serverInfo : gateServers.values()) {
            if (serverInfo.getChannel() != null && serverInfo.getChannel().isActive()) {
                sendToGateServer(serverInfo.getChannel(), messageId, message);
            }
        }
    }
    
    /**
     * 检查连接状态
     */
    private void checkConnections() {
        long currentTime = System.currentTimeMillis();
        long timeoutMillis = 60000; // 60秒超时
        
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
     * 根据通道获取GateServer信息
     */
    public GateServerInfo getGateServerByChannel(Channel channel) {
        return channelToServerMap.get(channel);
    }
    
    /**
     * 获取所有GateServer信息
     */
    public Map<Integer, GateServerInfo> getGateServers() {
        return new HashMap<>(gateServers);
    }
}