package com.gzc.just.play.last.war.sceneserver.connection;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * SceneServer connector
 * Responsible for establishing and maintaining connections from SceneServer to other servers
 */
@Component
public class SceneServerConnector {
    
    private static final Logger log = LoggerFactory.getLogger(SceneServerConnector.class);
    
    private final ServerConnectionManager connectionManager;
    
    @Value("${central.server.host:127.0.0.1}")
    private String centralServerHost;
    
    @Value("${central.server.port:6001}")
    private int centralServerPort;
    
    public SceneServerConnector(ServerConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }
    
    @PostConstruct
    public void initializeConnections() {
        log.info("Initializing SceneServer connections...");
        
        // Register server configuration
        connectionManager.registerServerConfig(
                ServerConnectionManager.ServerType.CENTRAL_SERVER,
                new ServerConnectionManager.ServerConfig(centralServerHost, centralServerPort)
        );
        
        // Establish connections
        establishConnections();
        
        // Start heartbeat detection
        connectionManager.startHeartbeat();
        
        log.info("SceneServer connections initialization completed");
    }
    
    /**
     * Establish server connections
     */
    private void establishConnections() {
        try {
            // Connect to central server
            connectionManager.establishConnection(
                ServerConnectionManager.ServerType.CENTRAL_SERVER
            );
            
            log.info("Successfully connected to Central Server");
        } catch (Exception e) {
            log.error("Failed to establish connection to Central Server", e);
        }
    }
    
    @PreDestroy
    public void shutdownConnections() {
        log.info("Shutting down SceneServer connections...");
        
        // Stop heartbeat
        connectionManager.stopHeartbeat();
        
        // Close all connections
        connectionManager.shutdownAll();
        
        log.info("SceneServer connections shut down");
    }
}