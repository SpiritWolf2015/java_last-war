package com.gzc.just.play.last.war.scene.gs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.netty.channel.Channel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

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
    
    protected ScheduledExecutorService createScheduler() {
        return scheduler;
    }
    
    public GateServerInfo getGateServer(int serverId) {
        return gateServers.get(serverId);
    }
    
    public Map<Integer, GateServerInfo> getGateServers() {
        return new HashMap<>(gateServers);
    }
    
    public Map<Channel, GateServerInfo> getChannelToServerMap() {
        return new HashMap<>(channelToServerMap);
    }
    
    public Map<Integer, GateServerInfo> getActiveGateServers() {
        Map<Integer, GateServerInfo> activeServers = new HashMap<>();
        for (Map.Entry<Integer, GateServerInfo> entry : gateServers.entrySet()) {
            Channel channel = null;
            // 查找对应的通道
            for (Map.Entry<Channel, GateServerInfo> channelEntry : channelToServerMap.entrySet()) {
                if (channelEntry.getValue().equals(entry.getValue())) {
                    channel = channelEntry.getKey();
                    break;
                }
            }
            
            if (channel != null && channel.isActive()) {
                activeServers.put(entry.getKey(), entry.getValue());
            }
        }
        return activeServers;
    }
    
    public int getGateServerCount() {
        return gateServers.size();
    }
    
    public void removeGateServer(Channel channel) {
        GateServerInfo serverInfo = channelToServerMap.get(channel);
        if (serverInfo != null) {
            gateServers.remove(serverInfo.getServerId());
            channelToServerMap.remove(channel);
            log.info("Removed GateServer: id={}", serverInfo.getServerId());
        }
    }
    
    @PostConstruct
    public void init() {
        log.info("Initializing GateServer manager...");

        scheduler.scheduleAtFixedRate(this::checkConnections, 30, 30, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void destroy() {
        log.info("Shutting down GateServer manager...");

        scheduler.shutdown();
    }

    public void addGateServer(Channel channel, GateServerInfo serverInfo) {
        gateServers.put(serverInfo.getServerId(), serverInfo);
        channelToServerMap.put(channel, serverInfo);

        log.info("Added GateServer: id={}", serverInfo.getServerId());
    }

    public void onGateServerAuthenticated(GateServerInfo serverInfo) {
        log.info("GateServer authenticated: id={}", serverInfo.getServerId());

    }

    public void onGateServerDisconnected(GateServerInfo serverInfo) {
        log.warn("GateServer disconnected: id={}", serverInfo.getServerId());

        gateServers.remove(serverInfo.getServerId());
        channelToServerMap.remove(serverInfo.getChannel());
    }

    public void onClientMessage(int sessionId, int messageId, String message) {
        log.info("Processing client message: sessionId={}, messageId={}", sessionId, messageId);
        String responseMessage = "Echo: " + message;

        if (gateServers.isEmpty()) {
            log.warn("No available GateServer to forward message");
            return;
        }

        GateServerInfo availableServer = gateServers.values().iterator().next();
//        sendToGateServer(availableServer.getChannel(), forwardMsg.getMessageId(), forwardMsg);
    }

    public void sendToGateServer(Channel channel, int messageId, Object message) {
        if (channel == null || !channel.isActive()) {
            log.warn("GateServer channel not active, cannot send message: {}", messageId);
            return;
        }

        try {
            //todo
            byte[] data = null;
            if (data == null) {
                log.error("Failed to serialize message: {}", messageId);
                return;
            }

//            channel.writeAndFlush(msg).addListener(future -> {
//                if (future.isSuccess()) {
//                    log.debug("Message sent to GateServer: {}", messageId);
//                } else {
//                    log.error("Failed to send message to GateServer: {}", messageId, future.cause());
//                }
//            });

        } catch (Exception e) {
            log.error("Error sending message to GateServer: {}", messageId, e);
        }
    }

    public void broadcastToGateServers(int messageId, Object message) {
        for (GateServerInfo serverInfo : gateServers.values()) {
            if (serverInfo.getChannel() != null && serverInfo.getChannel().isActive()) {
                sendToGateServer(serverInfo.getChannel(), messageId, message);
            }
        }
    }

    private void checkConnections() {
        log.debug("Checking connections for {} GateServers", gateServers.size());
        for (Map.Entry<Integer, GateServerInfo> entry : gateServers.entrySet()) {
            Channel channel = null;
            // 查找对应的通道
            for (Map.Entry<Channel, GateServerInfo> channelEntry : channelToServerMap.entrySet()) {
                if (channelEntry.getValue().equals(entry.getValue())) {
                    channel = channelEntry.getKey();
                    break;
                }
            }
            
            if (channel == null || !channel.isActive()) {
                log.warn("GateServer {} connection lost", entry.getKey());
                removeGateServer(channel);
            } else {
                entry.getValue().updatePingTime();
            }
        }
    }

    public GateServerInfo getGateServerByChannel(Channel channel) {
        return channelToServerMap.get(channel);
    }
}