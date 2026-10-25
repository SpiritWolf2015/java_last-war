package com.gzc.just.play.last.war.sceneserver.connection;

import com.gzc.just.play.last.war.common.connection.NacosAwareConnector;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;


import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;

/**
 * SceneServer connector
 * Responsible for establishing and maintaining connections from SceneServer to other servers
 * （强制 Nacos 服务发现模式）
 */
@Profile("!test")
@Component
public class SceneServerConnector extends NacosAwareConnector {

    public SceneServerConnector(@org.springframework.beans.factory.annotation.Qualifier(com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig.BEAN_NAME)
                     com.gzc.just.play.last.war.common.connection.ServerConnectionManager connectionManager) {
        super(connectionManager);
    }

    private static final Logger log = LoggerFactory.getLogger(SceneServerConnector.class);

    @PostConstruct
    public void init() {
        log.info("Initializing SceneServer connections...");
        initializeConnections();
        log.info("SceneServer connections initialization completed");
    }

    @Override
    protected Map<String, ServerConnectionManager.ServerType> getDependencies() {
        Map<String, ServerConnectionManager.ServerType> dependencies = new HashMap<>();
        // Nacos服务名与ServerType的映射
        dependencies.put("central-server", ServerConnectionManager.ServerType.CENTRAL_SERVER);
        return dependencies;
    }

    @PreDestroy
    public void shutdown() {
        log.info("Shutting down SceneServer connections...");
        shutdownConnections();
        log.info("SceneServer connections shut down");
    }
}