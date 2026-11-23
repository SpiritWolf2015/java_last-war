package com.gzc.just.play.last.war.robotclient.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientApplication;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.RobotShutdownHook;

/**
 * 运行时装配接线门禁（wire-runtime-assembly 子批 2e · robot-client）。
 *
 * <p>对应 spec delta 的 S4 / S5 / S6：启动全链路可达、生命周期回调显式化、外部连接开关可控。
 * robot-client 是客户端、无 Netty 监听端口，故 S6 以 {@code auto-connect=false} 下
 * 「管理器未初始化、未创建机器人」替代前几服的「不 bind」断言。
 * 通过 mock 客户端与 {@code lastwar.robot.auto-connect=false} 避免真连 Nacos / Gate，属可控门禁。
 */
@DisplayName("RobotClient：运行时装配接线门禁")
class RobotRuntimeWiringTest {

    private static final List<Class<?>> WIRED_CLASSES = List.of(
        NacosServiceRegistry.class,
        NacosServiceDiscovery.class,
        MessageHandlerScanner.class,
        RobotProcessGraphEntry.class,
        RobotClientManager.class,
        NacosServiceWatcher.class,
        RobotClientProperties.class,
        RobotClientApplication.class,
        RobotShutdownHook.class);

    /** S4：启动与关闭 SHALL 完成完整装配图构建，无容器参与。 */
    @Test
    void scenarioS4_startAndCloseBuildsFullGraph() {
        RobotRuntimeBootstrap bootstrap = bootstrap();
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

    /** S6：关闭 auto-connect SHALL 仍完成装配，且不初始化管理器 / 不创建机器人 / 不真连外部服务。 */
    @Test
    void scenarioS6_autoConnectDisabledDoesNotConnect() {
        RobotRuntimeBootstrap bootstrap = bootstrap();
        bootstrap.start(controlledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            assertNotNull(bootstrap.getGraphEntry(), "graph entry must be built by start()");
            assertTrue(bootstrap.getProperties().isEnabled(), "enabled must be injected from config by start()");
            assertFalse(bootstrap.getRobotClientManager().isRunning(),
                "manager must not be initialized when auto-connect is disabled");
            assertEquals(0, bootstrap.getRobotClientManager().getRobotCount(),
                "no robot may be connected when auto-connect is disabled");
        } finally {
            bootstrap.close();
        }
    }

    /** 构造装配入口，服务发现与注册使用 mock，SHALL NOT 真连 Nacos。 */
    private static RobotRuntimeBootstrap bootstrap() {
        return new RobotRuntimeBootstrap(mock(ServiceDiscovery.class), mock(ServiceRegistry.class));
    }

    /** 构造可控配置快照：启用客户端但不真连外部服务，等待超时置 0 使误触真连时快速失败。 */
    private static ServerConfig controlledConfig() {
        return new ServerConfig(Map.of(
            "robot.client.enabled", "true",
            "lastwar.robot.auto-connect", "false",
            "robot.client.service-wait-timeout-ms", "0"));
    }
}
