package com.gzc.just.play.last.war.sceneserver.connection;

import java.util.HashMap;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.NacosAwareConnector;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleSyncAllBattleInfoService;
import com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig;

/**
 * SceneServer 的连接器，负责建立并维护 SceneServer 到其它服务器的连接
 * （强制 Nacos 服务发现模式）
 */
@Profile("!test")
@Component
public class SceneServerConnector extends NacosAwareConnector {

    public SceneServerConnector(
        @Qualifier(SceneConnectionManagerConfig.BEAN_NAME) ServerConnectionManager connectionManager) {
        super(connectionManager);
    }

    /** 战斗对账上报服务（非 test profile 下由容器注入） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BattleSyncAllBattleInfoService battleSyncAllBattleInfoService;

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneServerConnector.class);

    @PostConstruct
    public void init() {
        LOGGER.info("Initializing SceneServer connections...");
        initializeConnections();
        LOGGER.info("SceneServer connections initialization completed");
    }

    /**
     * 与 CentralServer 建链/重连成功后上报战斗对账信息
     * （对齐 C++ {@code EVT_SS2CS_SyncAllGameInfo} -> {@code PostMsgToCS_SyncAllBattleInfo}，
     * {@code SSBattleMgr.cpp:121-122}）。
     */
    @Override
    protected void onConnected(String serviceName,
        ConnectionServerType serverType,
        com.gzc.just.play.last.war.common.distributed.ServiceInstance instance,
        io.netty.channel.Channel channel) {
        if (serverType != ConnectionServerType.CENTRAL_SERVER
            || battleSyncAllBattleInfoService == null) {
            return;
        }
        try {
            battleSyncAllBattleInfoService.reportToCentral();
        } catch (Exception e) {
            LOGGER.error("Failed to report SyncAllBattleInfo to CentralServer", e);
        }
    }

    @Override
    protected Map<String, ConnectionServerType> getDependencies() {
        Map<String, ConnectionServerType> dependencies = new HashMap<>();
        // Nacos服务名与ServerType的映射
        dependencies.put("central-server", ConnectionServerType.CENTRAL_SERVER);
        return dependencies;
    }

    @PreDestroy
    public void shutdown() {
        LOGGER.info("Shutting down SceneServer connections...");
        shutdownConnections();
        LOGGER.info("SceneServer connections shut down");
    }
}
