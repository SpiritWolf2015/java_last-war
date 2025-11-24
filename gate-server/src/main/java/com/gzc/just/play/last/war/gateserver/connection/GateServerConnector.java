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
    
    @Value("${server.central.host:localhost}")
    private String centralServerHost;
    
    @Value("${server.central.port:8001}")
    private int centralServerPort;
    
    @Value("${server.scene.host:localhost}")
    private String sceneServerHost;
    
    @Value("${server.scene.port:8005}")
    private int sceneServerPort;
    
    @Value("${server.login.host:localhost}")
    private String loginServerHost;
    
    @Value("${server.login.port:8003}")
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
