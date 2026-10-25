package com.gzc.just.play.last.war.gateserver.connection;


import com.gzc.just.play.last.war.common.connection.NacosAwareConnector;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;

/**
 * GateServer connector
 * Responsible for establishing and maintaining connections from GateServer to other servers
 * （强制 Nacos 服务发现模式）
 */
@Component
public class GateServerConnector extends NacosAwareConnector {

    public GateServerConnector(@org.springframework.beans.factory.annotation.Qualifier(com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig.BEAN_NAME)
                     com.gzc.just.play.last.war.common.connection.ServerConnectionManager connectionManager) {
        super(connectionManager);
    }

    private static final Logger log = LoggerFactory.getLogger(GateServerConnector.class);

    /** GateServerId（gsid），用于向 Scene 注册并支持 Scene 按GS定向回推 */
    @Value("${gate.server.id:1}")
    private int gateServerId;

    /** Scene<->Gate 注册密码（需与 scene.server.password 一致） */
    @Value("${scene.server.password:test_password}")
    private String sceneServerPassword;

    @PostConstruct
    public void init() {
        log.info("Initializing GateServer connections...");
        initializeConnections();
        log.info("GateServer connections initialization completed");
    }

    @Override
    protected Map<String, ServerConnectionManager.ServerType> getDependencies() {
        Map<String, ServerConnectionManager.ServerType> dependencies = new HashMap<>();
        // Nacos服务名与ServerType的映射
        // CentralServer 为 GS 单独开了一个端口（C++ GSPort），服务名 central-server-gs
        dependencies.put("central-server-gs", ServerConnectionManager.ServerType.CENTRAL_SERVER);
        dependencies.put("scene-server", ServerConnectionManager.ServerType.SCENE_SERVER);
        dependencies.put("login-server", ServerConnectionManager.ServerType.LOGIN_SERVER);
        return dependencies;
    }

    @Override
    protected void onConnected(String serviceName,
                               ServerConnectionManager.ServerType serverType,
                               ServiceInstance instance,
                               Channel channel) {
        // 连接到 Scene 后发送注册（AskRegiste）：让 Scene 建立 gsid->Channel 路由表
        if (serverType != ServerConnectionManager.ServerType.SCENE_SERVER) {
            return;
        }
        try {
            GSToSS.AskRegiste reg = GSToSS.AskRegiste.newBuilder()
                    .setMsgid(GSToSS.MsgID.eMsgToSSFromGS_AskRegiste)
                    .setGsid(gateServerId)
                    .setPwd(sceneServerPassword)
                    .build();
            connectionManager.sendMsg(ServerConnectionManager.ServerType.SCENE_SERVER,
                    GSToSS.MsgID.eMsgToSSFromGS_AskRegiste_VALUE,
                    reg);
            log.info("Sent AskRegiste to SceneServer: gsid={}, channel={}", gateServerId, channel.remoteAddress());
        } catch (Exception e) {
            log.error("Failed to send AskRegiste to SceneServer", e);
        }
    }

    @PreDestroy
    public void shutdown() {
        log.info("Shutting down GateServer connections...");
        shutdownConnections();
        log.info("GateServer connections shut down");
    }

    /**
     * Get connection manager instance
     * @return ServerConnectionManager instance
     */
    public ServerConnectionManager getConnectionManager() {
        return connectionManager;
    }
}