package com.gzc.just.play.last.war.centralserver.connection;

import com.gzc.just.play.last.war.common.connection.NacosAwareConnector;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;


import jakarta.annotation.PostConstruct;

import jakarta.annotation.PreDestroy;

import java.util.HashMap;
import java.util.Map;


@Slf4j
@Component("central-centralServerConnector")
public class CentralServerConnector extends NacosAwareConnector {

    public CentralServerConnector(@org.springframework.beans.factory.annotation.Qualifier(com.gzc.just.play.last.war.centralserver.config.CentralConnectionManagerConfig.BEAN_NAME)
                     com.gzc.just.play.last.war.common.connection.ServerConnectionManager connectionManager) {
        super(connectionManager);
    }

    @PostConstruct
    public void init() {
        log.info("Initializing CentralServer connections...");
        initializeConnections();
        log.info("CentralServer connections initialization completed");
    }

    @Override
    protected Map<String, ServerConnectionManager.ServerType> getDependencies() {
        Map<String, ServerConnectionManager.ServerType> dependencies = new HashMap<>();
        // Nacos服务名与ServerType的映射
        dependencies.put("scene-server", ServerConnectionManager.ServerType.SCENE_SERVER);
        dependencies.put("login-server", ServerConnectionManager.ServerType.LOGIN_SERVER);
        dependencies.put("balance-server", ServerConnectionManager.ServerType.BALANCE_SERVER);
        return dependencies;
    }

    /**
     * 获取连接管理器
     */
    public ServerConnectionManager getConnectionManager() {
        return connectionManager;
    }

    @PreDestroy
    public void shutdown() {
        log.info("Shutting down CentralServer connections...");
        shutdownConnections();
        log.info("CentralServer connections shutdown completed");
    }
}
