package com.gzc.just.play.last.war.gate.ss;

import com.gzc.just.play.last.war.common.message.gstoss.*;
import com.gzc.just.play.last.war.common.router.ServerMessageRouter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * SceneServer连接管理器
 */
@Slf4j
@Component
public class SceneServerManager {
    
    @Value("${scene.server.host:127.0.0.1}")
    private String sceneServerHost;
    
    @Value("${scene.server.port:50001}")
    private int sceneServerPort;
    
    @Value("${gate.server.id:1}")
    private int gateServerId;
    
    @Value("${gate.server.password:test_password}")
    private String gateServerPassword;
    
    @Autowired
    private ServerMessageRouter messageRouter;
    
    private final Map<Integer, SceneServerInfo> sceneServers = new HashMap<>();
    private final Map<Integer, SceneServerClient> sceneServerClients = new HashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private int serverIdCounter = 1;
    
    @PostConstruct
    public void init() {
        log.info("Initializing SceneServer manager...");
        
        // 启动连接检查任务
        scheduler.scheduleAtFixedRate(this::checkConnections, 30, 30, TimeUnit.SECONDS);
        
        // 添加一个默认的SceneServer
        addSceneServer(sceneServerHost, sceneServerPort);
    }
    
    @PreDestroy
    public void destroy() {
        log.info("Shutting down SceneServer manager...");
        
        // 断开所有连接
        for (SceneServerClient client : sceneServerClients.values()) {
            client.disconnect();
        }
        
        scheduler.shutdown();
    }
    
    /**
     * 添加SceneServer
     */
    public void addSceneServer(String host, int port) {
        SceneServerInfo serverInfo = new SceneServerInfo();
        serverInfo.setServerId(serverIdCounter++);
        serverInfo.setHost(host);
        serverInfo.setPort(port);
        
        sceneServers.put(serverInfo.getServerId(), serverInfo);
        
        // 创建客户端连接
        SceneServerHandler handler = new SceneServerHandler(serverInfo, this);
        SceneServerClient client = new SceneServerClient(serverInfo, handler);
        sceneServerClients.put(serverInfo.getServerId(), client);
        
        // 尝试连接
        if (client.connect()) {
            log.info("Connected to SceneServer {}:{}", host, port);
        } else {
            log.error("Failed to connect to SceneServer {}:{}", host, port);
        }
    }
    
    /**
     * SceneServer注册成功
     */
    public void onSceneServerRegistered(SceneServerInfo serverInfo) {
        log.info("SceneServer registered: {}", serverInfo.getServerId());
        // 可以在这里进行一些初始化操作
    }
    
    /**
     * SceneServer断开连接
     */
    public void onSceneServerDisconnected(SceneServerInfo serverInfo) {
        log.warn("SceneServer disconnected: {}", serverInfo.getServerId());
        
        // 尝试重新连接
        scheduler.schedule(() -> {
            SceneServerClient client = sceneServerClients.get(serverInfo.getServerId());
            if (client != null) {
                log.info("Attempting to reconnect to SceneServer {}:{}", 
                         serverInfo.getHost(), serverInfo.getPort());
                if (!client.connect()) {
                    log.error("Failed to reconnect to SceneServer {}:{}", 
                              serverInfo.getHost(), serverInfo.getPort());
                }
            }
        }, 10, TimeUnit.SECONDS);
    }
    
    /**
     * 转发消息到SceneServer
     */
    public boolean forwardToSceneServer(int sessionId, int messageId, byte[] message) {
        // 简单的负载均衡，选择第一个可用的SceneServer
        for (SceneServerClient client : sceneServerClients.values()) {
            if (client.isConnected()) {
                GS2SSReportGCMsg reportMsg = new GS2SSReportGCMsg();
                reportMsg.setSessionId(sessionId);
                reportMsg.setMessage(new String(message));
                reportMsg.setOtherMessageId(messageId);
                
                return client.sendMessage(reportMsg.getMessageId(), reportMsg);
            }
        }
        
        log.warn("No available SceneServer for message forwarding");
        return false;
    }
    
    /**
     * 处理转发到客户端的消息
     */
    public void onForwardToClients(SS2GSOrderPostToGC order) {
        for (SS2GSOrderPostToGC.UserNetInfo userInfo : order.getUserNetInfoList()) {
            // 检查目标是否是当前GateServer
            if (userInfo.getGateServerId() == gateServerId) {
                // 转发消息到指定的客户端
                messageRouter.sendToClient(userInfo.getGateClientId(), 
                                        order.getOtherMessageId(), 
                                        order.getMessage().getBytes());
            }
        }
    }
    
    /**
     * 处理踢出客户端的请求
     */
    public void onKickoutClient(int gateClientId) {
        // 踢出指定的客户端
        messageRouter.disconnectClient(gateClientId);
    }
    
    /**
     * 检查连接状态
     */
    private void checkConnections() {
        long currentTime = System.currentTimeMillis();
        long timeoutMillis = 60000; // 60秒超时
        
        for (SceneServerClient client : sceneServerClients.values()) {
            if (client.isConnected()) {
                SceneServerInfo serverInfo = client.getServerInfo();
                if (serverInfo.isTimeout(timeoutMillis)) {
                    log.warn("SceneServer {} connection timeout, reconnecting...", 
                             serverInfo.getServerId());
                    client.disconnect();
                    
                    // 重新连接
                    scheduler.schedule(() -> {
                        log.info("Attempting to reconnect to SceneServer {}:{}", 
                                 serverInfo.getHost(), serverInfo.getPort());
                        if (!client.connect()) {
                            log.error("Failed to reconnect to SceneServer {}:{}", 
                                      serverInfo.getHost(), serverInfo.getPort());
                        }
                    }, 5, TimeUnit.SECONDS);
                }
            }
        }
    }
    
    /**
     * 获取所有SceneServer信息
     */
    public Map<Integer, SceneServerInfo> getSceneServers() {
        return new HashMap<>(sceneServers);
    }
    
    /**
     * 获取SceneServer客户端
     */
    public SceneServerClient getSceneServerClient(int serverId) {
        return sceneServerClients.get(serverId);
    }
}