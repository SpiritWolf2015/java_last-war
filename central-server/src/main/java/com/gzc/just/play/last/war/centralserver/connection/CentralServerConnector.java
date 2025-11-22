package com.gzc.just.play.last.war.centralserver.connection;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

@Slf4j
@Component
@RequiredArgsConstructor
public class CentralServerConnector {
    
    private final ServerConnectionManager connectionManager;
    
    @Value("${server.scene.host:localhost}")
    private String sceneServerHost;
    
    @Value("${server.scene.port:8005}")
    private int sceneServerPort;
    
    @Value("${server.login.host:localhost}")
    private String loginServerHost;
    
    @Value("${server.login.port:8003}")
    private int loginServerPort;
    
    @Value("${server.balance.host:localhost}")
    private String balanceServerHost;
    
    @Value("${server.balance.port:8004}")
    private int balanceServerPort;
    
    @PostConstruct
    public void initializeConnections() {
        log.info("Initializing CentralServer connections...");
        
        connectionManager.registerServerConfig(
                ServerConnectionManager.ServerType.SCENE_SERVER,
                new ServerConnectionManager.ServerConfig(sceneServerHost, sceneServerPort)
        );
        
        connectionManager.registerServerConfig(
                ServerConnectionManager.ServerType.LOGIN_SERVER,
                new ServerConnectionManager.ServerConfig(loginServerHost, loginServerPort)
        );
        
        connectionManager.registerServerConfig(
                ServerConnectionManager.ServerType.BALANCE_SERVER,
                new ServerConnectionManager.ServerConfig(balanceServerHost, balanceServerPort)
        );
        
        establishConnections();
        
        connectionManager.startHeartbeat();
        
        log.info("CentralServer connections initialization completed");
    }
    
    private void establishConnections() {
        connectionManager.connectToServer(ServerConnectionManager.ServerType.SCENE_SERVER)
                .thenAccept(channel -> log.info("Connected to SceneServer"))
                .exceptionally(throwable -> {
                    log.error("Failed to connect to SceneServer", throwable);
                    return null;
                });
        
        connectionManager.connectToServer(ServerConnectionManager.ServerType.LOGIN_SERVER)
                .thenAccept(channel -> log.info("Connected to LoginServer"))
                .exceptionally(throwable -> {
                    log.error("Failed to connect to LoginServer", throwable);
                    return null;
                });
        
        connectionManager.connectToServer(ServerConnectionManager.ServerType.BALANCE_SERVER)
                .thenAccept(channel -> log.info("Connected to BalanceServer"))
                .exceptionally(throwable -> {
                    log.error("Failed to connect to BalanceServer", throwable);
                    return null;
                });
    }
    
    @PreDestroy
    public void shutdown() {
        log.info("Shutting down CentralServer connections...");
        connectionManager.shutdown();
        log.info("CentralServer connections shutdown completed");
    }
}