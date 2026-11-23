package com.gzc.just.play.last.war.sceneserver.bootstrap;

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

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.sceneserver.SceneNettyServer;
import com.gzc.just.play.last.war.sceneserver.SceneServerApplication;
import com.gzc.just.play.last.war.sceneserver.config.SsLocalCfgManager;
import com.gzc.just.play.last.war.sceneserver.connection.SceneCfgSyncService;
import com.gzc.just.play.last.war.sceneserver.connection.SceneServerConnector;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;

/**
 * 运行时装配接线门禁（wire-runtime-assembly 子批 2d · scene-server）。
 *
 * <p>对应 spec delta 的 S4 / S5 / S6：启动全链路可达、生命周期回调显式化、网络开关可控。
 * 通过显式注入的 mock 客户端与 {@code lastwar.netty.auto-start=false} 避免真实外部依赖，属可控门禁。
 */
@DisplayName("SceneServer：运行时装配接线门禁")
class SceneRuntimeWiringTest {

    private static final List<Class<?>> WIRED_CLASSES = List.of(
        VirtualThreadNettyServer.class,
        NacosServiceRegistry.class,
        NacosServiceDiscovery.class,
        MessageHandlerScanner.class,
        ProcessGraphEntry.class,
        SceneServerConnector.class,
        SceneCfgSyncService.class,
        SsLocalCfgManager.class,
        GateServerManager.class,
        SceneNettyServer.class,
        SceneServerApplication.class);

    /** S4：启动与关闭 SHALL 完成完整装配图构建，无容器参与。 */
    @Test
    void scenarioS4_startAndCloseBuildsFullGraph() {
        SceneRuntimeBootstrap bootstrap = bootstrap();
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

    /** S6：关闭网络自动启动 SHALL 仍完成装配，端口 SHALL 显式注入且不绑定端口。 */
    @Test
    void scenarioS6_autoStartDisabledDoesNotBind() throws Exception {
        SceneRuntimeBootstrap bootstrap = bootstrap();
        bootstrap.start(controlledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            Field portField = VirtualThreadNettyServer.class.getDeclaredField("port");
            portField.setAccessible(true);
            Field channelField = VirtualThreadNettyServer.class.getDeclaredField("serverChannel");
            channelField.setAccessible(true);
            assertNotNull(bootstrap.getSceneNettyServer(), "netty server must be configured by start()");
            assertEquals(50001, portField.get(bootstrap.getSceneNettyServer()),
                "port must be injected from config by configure()");
            assertNull(channelField.get(bootstrap.getSceneNettyServer()),
                "no TCP channel may be bound when auto-start is disabled");
        } finally {
            bootstrap.close();
        }
    }

    /** 构造装配入口，服务发现与注册使用 mock，SHALL NOT 真连 Nacos。 */
    private static SceneRuntimeBootstrap bootstrap() {
        return new SceneRuntimeBootstrap(mock(ServiceDiscovery.class), mock(ServiceRegistry.class));
    }

    /** 构造可控配置快照：关闭网络自动启动，Nacos 开关保持 true 由 mock 客户端隔离。 */
    private static ServerConfig controlledConfig() {
        return new ServerConfig(Map.of(
            "lastwar.netty.auto-start", "false",
            "scene.server.port", "50001",
            "scene.server.host", "127.0.0.1",
            "scene.server.id", "1",
            "scene.server.password", "scene_password",
            "spring.cloud.nacos.discovery.enabled", "true"));
    }
}
