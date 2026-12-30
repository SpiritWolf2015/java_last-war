package com.gzc.just.play.last.war.gateserver.connection;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Named;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.NacosAwareConnector;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;

/**
 * GateServer 连接器
 * 负责建立并维护 GateServer 到其它服务器的连接
 * （强制 Nacos 服务发现模式）
 */
public class GateServerConnector extends NacosAwareConnector implements ProcessService {

    @Inject
    public GateServerConnector(
        @Named(GateConnectionManagerConfig.BEAN_NAME) ServerConnectionManager connectionManager) {
        super(connectionManager);
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GateServerConnector.class);

    /** GateServerId（gsid），用于向 Scene 注册并支持 Scene 按GS定向回推 */
    private int gateServerId;

    /** Scene<->Gate 注册密码（需与 scene.server.password 一致） */
    private String sceneServerPassword;

    /**
     * 显式注入 Nacos 依赖与配置值，替代容器对字段的隐式注入。
     *
     * @param nacosEnabled Nacos 是否启用
     * @param serviceDiscovery 服务发现客户端
     * @param gateServerId 网关服 ID
     * @param scenePassword 向 Scene 注册的密码
     */
    public void configure(boolean nacosEnabled, ServiceDiscovery serviceDiscovery,
        int gateServerId, String scenePassword) {
        this.nacosEnabled = nacosEnabled;
        this.serviceDiscovery = serviceDiscovery;
        this.gateServerId = gateServerId;
        this.sceneServerPassword = scenePassword;
    }

    /** 初始化服务器间连接，由启动壳显式调用。 */
    public void init() {
        LOGGER.info("Initializing GateServer connections...");
        initializeConnections();
        LOGGER.info("GateServer connections initialization completed");
    }

    @Override
    protected Map<String, ConnectionServerType> getDependencies() {
        Map<String, ConnectionServerType> dependencies = new HashMap<>();
        // Nacos服务名与ServerType的映射
        // CentralServer 为 GS 单独开了一个端口（C++ GSPort），服务名 central-server-gs
        dependencies.put("central-server-gs", ConnectionServerType.CENTRAL_SERVER);
        dependencies.put("scene-server", ConnectionServerType.SCENE_SERVER);
        dependencies.put("login-server", ConnectionServerType.LOGIN_SERVER);
        return dependencies;
    }

    @Override
    protected void onConnected(String serviceName,
        ConnectionServerType serverType,
        ServiceInstance instance,
        Channel channel) {
        // 连接到 Scene 后发送注册（AskRegiste）：让 Scene 建立 gsid->Channel 路由表
        if (serverType != ConnectionServerType.SCENE_SERVER) {
            return;
        }
        try {
            GSToSS.AskRegiste reg = GSToSS.AskRegiste.newBuilder()
                .setMsgid(GSToSS.MsgID.eMsgToSSFromGS_AskRegiste)
                .setGsid(gateServerId)
                .setPwd(sceneServerPassword)
                .build();
            connectionManager.sendMsg(ConnectionServerType.SCENE_SERVER,
                GSToSS.MsgID.eMsgToSSFromGS_AskRegiste_VALUE,
                reg);
            LOGGER.info("Sent AskRegiste to SceneServer: gsid={}, channel={}", gateServerId, channel.remoteAddress());
        } catch (Exception e) {
            LOGGER.error("Failed to send AskRegiste to SceneServer", e);
        }
    }

    /** 关闭服务器间连接，由启动壳关闭时显式调用。 */
    public void shutdown() {
        LOGGER.info("Shutting down GateServer connections...");
        shutdownConnections();
        LOGGER.info("GateServer connections shut down");
    }

    /**
     * 获取连接管理器实例
     * @return ServerConnectionManager 实例
     */
    public ServerConnectionManager getConnectionManager() {
        return connectionManager;
    }
}
