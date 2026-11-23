package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.CentralGsNettyServer;
import com.gzc.just.play.last.war.centralserver.CentralNettyServer;
import com.gzc.just.play.last.war.centralserver.CentralServerApplication;
import com.gzc.just.play.last.war.centralserver.battle.BattleAchievementFacade;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsSkillCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.quest.QuestBootstrap;
import com.gzc.just.play.last.war.centralserver.repository.JdbcStatusRepository;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;

/**
 * 运行时装配接线门禁（wire-runtime-assembly 子批 2c · central-server）。
 *
 * <p>对应 spec delta 的 S4 / S5 / S6：启动全链路可达、生命周期回调显式化、网络开关可控。
 * 通过显式注入的 mock 客户端与内存 SQLite 避免真实外部依赖，属可控门禁。
 */
@DisplayName("CentralServer：运行时装配接线门禁")
class CentralRuntimeWiringTest {

    private static final List<Class<?>> WIRED_CLASSES = List.of(
        VirtualThreadNettyServer.class,
        NacosServiceRegistry.class,
        NacosServiceDiscovery.class,
        MessageHandlerScanner.class,
        CentralProcessGraphEntry.class,
        CentralServerConnector.class,
        BattleAchievementFacade.class,
        BattleManager.class,
        CentralServerConfig.class,
        MapLogicCfgManager.class,
        CsCfgManager.class,
        CsSkillCfgManager.class,
        CsUserCfgManager.class,
        QuestBootstrap.class,
        JdbcStatusRepository.class,
        MatchmakingService.class,
        UserStatusService.class,
        AsyncPersistenceManager.class,
        CentralNettyServer.class,
        CentralGsNettyServer.class,
        CentralServerApplication.class);

    /** S4：启动与关闭 SHALL 完成完整装配图构建，无容器参与。 */
    @Test
    void scenarioS4_startAndCloseBuildsFullGraph() {
        CentralRuntimeBootstrap bootstrap = bootstrap();
        bootstrap.start(controlledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            assertNotNull(bootstrap.getGraphEntry(), "graph entry must be built by start()");
            assertNotNull(bootstrap.getGraphEntry().getGlobalActor(), "global actor must be provided by the graph");
            assertTrue(bootstrap.getGraphEntry().getGlobalActor().isRunning(), "global actor must be started");
        } finally {
            bootstrap.close();
        }
        assertFalse(bootstrap.getGraphEntry().getGlobalActor().isRunning(), "global actor must be stopped by close()");
    }

    /** S5：接线链路上的类 SHALL NOT 依赖容器生命周期注解。 */
    @Test
    void scenarioS5_noContainerLifecycleAnnotations() {
        for (Class<?> cls : WIRED_CLASSES) {
            for (Method method : cls.getDeclaredMethods()) {
                assertFalse(method.isAnnotationPresent(PostConstruct.class),
                    cls.getSimpleName() + "#" + method.getName() + " must not depend on @PostConstruct");
                assertFalse(method.isAnnotationPresent(PreDestroy.class),
                    cls.getSimpleName() + "#" + method.getName() + " must not depend on @PreDestroy");
            }
        }
    }

    /** S6：关闭网络自动启动 SHALL 仍完成装配，双端口 SHALL 显式注入且不绑定端口。 */
    @Test
    void scenarioS6_autoStartDisabledDoesNotBind() throws Exception {
        CentralRuntimeBootstrap bootstrap = bootstrap();
        bootstrap.start(controlledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            Field portField = VirtualThreadNettyServer.class.getDeclaredField("port");
            portField.setAccessible(true);
            Field channelField = VirtualThreadNettyServer.class.getDeclaredField("serverChannel");
            channelField.setAccessible(true);
            assertNotNull(bootstrap.getCentralNettyServer(), "main netty server must be configured by start()");
            assertEquals(60001, portField.get(bootstrap.getCentralNettyServer()),
                "main port must be injected from config by configure()");
            assertNull(channelField.get(bootstrap.getCentralNettyServer()),
                "no TCP channel may be bound when auto-start is disabled");
            assertNotNull(bootstrap.getCentralGsNettyServer(), "GS netty server must be configured by start()");
            assertEquals(60002, portField.get(bootstrap.getCentralGsNettyServer()),
                "GS port must be injected from config by configure()");
            assertNull(channelField.get(bootstrap.getCentralGsNettyServer()),
                "no TCP channel may be bound on GS port when auto-start is disabled");
        } finally {
            bootstrap.close();
        }
    }

    /** 构造装配入口，服务发现与注册使用 mock，SHALL NOT 真连 Nacos。 */
    private static CentralRuntimeBootstrap bootstrap() {
        return new CentralRuntimeBootstrap(mock(ServiceDiscovery.class), mock(ServiceRegistry.class));
    }

    /** 构造可控配置快照：关闭网络自动启动，SQLite 走 target 下临时文件库（跨连接共享且 git 忽略）。 */
    private static ServerConfig controlledConfig() {
        return new ServerConfig(Map.of(
            "lastwar.netty.auto-start", "false",
            "sqlite.database.path", "target/central-runtime-wiring.db"));
    }
}
