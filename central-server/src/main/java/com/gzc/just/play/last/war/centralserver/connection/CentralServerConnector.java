package com.gzc.just.play.last.war.centralserver.connection;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Named;

import lombok.extern.slf4j.Slf4j;

import com.gzc.just.play.last.war.centralserver.config.CentralConnectionManagerConfig;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.NacosAwareConnector;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

@Slf4j
public class CentralServerConnector extends NacosAwareConnector {

    public CentralServerConnector(
        @Named(CentralConnectionManagerConfig.BEAN_NAME) ServerConnectionManager connectionManager) {
        super(connectionManager);
    }

    /**
     * 显式注入 Nacos 依赖，替代容器对基类 protected 字段的隐式注入。
     *
     * @param nacosEnabled Nacos 是否启用
     * @param serviceDiscovery 服务发现客户端
     */
    public void configure(boolean nacosEnabled, ServiceDiscovery serviceDiscovery) {
        this.nacosEnabled = nacosEnabled;
        this.serviceDiscovery = serviceDiscovery;
    }

    /** 由启动壳显式调用。 */
    public void init() {
        log.info("Initializing CentralServer connections...");
        initializeConnections();
        log.info("CentralServer connections initialization completed");
    }

    @Override
    protected Map<String, ConnectionServerType> getDependencies() {
        Map<String, ConnectionServerType> dependencies = new HashMap<>();
        // Nacos服务名与ServerType的映射
        dependencies.put("scene-server", ConnectionServerType.SCENE_SERVER);
        dependencies.put("login-server", ConnectionServerType.LOGIN_SERVER);
        dependencies.put("balance-server", ConnectionServerType.BALANCE_SERVER);
        return dependencies;
    }

    /**
     * 获取连接管理器
     */
    public ServerConnectionManager getConnectionManager() {
        return connectionManager;
    }

    /** 由启动壳关闭时显式调用。 */
    public void shutdown() {
        log.info("Shutting down CentralServer connections...");
        shutdownConnections();
        log.info("CentralServer connections shutdown completed");
    }
}
