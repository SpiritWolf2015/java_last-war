package com.gzc.just.play.last.war.gateserver.connection;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * GateServer connector
 * Responsible for establishing and maintaining connections from GateServer to other servers
 */
@Component
public class GateServerConnector {
    
    private static final Logger log = LoggerFactory.getLogger(GateServerConnector.class);
    
    private final ServerConnectionManager connectionManager;
    
    @Value("${central.server.host:127.0.0.1}")
    private String centralServerHost;
    
    @Value("${central.server.port:6001}")
    private int centralServerPort;
    
    @Value("${scene.server.host:127.0.0.1}")
    private String sceneServerHost;
    
    @Value("${scene.server.port:50001}")
    private int sceneServerPort;
    
    @Value("${login.server.host:127.0.0.1}")
    private String loginServerHost;
    
    @Value("${login.server.port:30001}")
    private int loginServerPort;
    
    public GateServerConnector(ServerConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }
    
    @PostConstruct
    public void initializeConnections() {
        log.info("Initializing GateServer connections...");
        
        // Register server configuration
        connectionManager.registerServerConfig(
                ServerConnectionManager.ServerType.CENTRAL_SERVER,
                new ServerConnectionManager.ServerConfig(centralServerHost, centralServerPort)
        );
        
        connectionManager.registerServerConfig(
                ServerConnectionManager.ServerType.SCENE_SERVER,
                new ServerConnectionManager.ServerConfig(sceneServerHost, sceneServerPort)
        );
        
        connectionManager.registerServerConfig(
                ServerConnectionManager.ServerType.LOGIN_SERVER,
                new ServerConnectionManager.ServerConfig(loginServerHost, loginServerPort)
        );
        
        log.info("GateServer connections configured");
    }
    
    @PreDestroy
    public void shutdownConnections() {
        log.info("Shutting down GateServer connections...");
        
        // Close all connections
        connectionManager.shutdownAll();
        
        log.info("GateServer connections shut down");
    }
    
    /**
     * Get the connection manager instance
     * @return ServerConnectionManager instance
     */
    public ServerConnectionManager getConnectionManager() {
        return connectionManager;
    }
}
