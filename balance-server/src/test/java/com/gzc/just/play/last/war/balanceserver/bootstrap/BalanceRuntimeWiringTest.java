package com.gzc.just.play.last.war.balanceserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.balanceserver.BalanceNettyServer;
import com.gzc.just.play.last.war.balanceserver.BalanceServerApplication;
import com.gzc.just.play.last.war.balanceserver.handler.BalanceLoginHandler;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.DeploymentModeFactory;
import com.gzc.just.play.last.war.common.config.ProcessConfigFactoryDao;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;

/**
 * 运行时装配接线门禁（wire-runtime-assembly 子批 2 · balance-server）。
 *
 * <p>对应 spec delta 的 S4 / S5 / S6：启动全链路可达、生命周期回调显式化、网络开关可控。
 * 通过显式注入的 mock 客户端避免真实连接 Nacos，属可控门禁。
 */
@DisplayName("BalanceServer：运行时装配接线门禁")
class BalanceRuntimeWiringTest {

    private static final List<Class<?>> WIRED_CLASSES = List.of(
        VirtualThreadNettyServer.class,
        NacosServiceRegistry.class,
        NacosServiceDiscovery.class,
        MessageHandlerScanner.class,
        BalanceProcessGraphEntry.class,
        BalanceLoginHandler.class,
        BalanceNettyServer.class,
        BalanceServerApplication.class);

    /** S4：启动与关闭 SHALL 完成完整装配图构建，无容器参与。 */
    @Test
    void scenarioS4_startAndCloseBuildsFullGraph() throws Exception {
        BalanceRuntimeBootstrap bootstrap = bootstrap();
        bootstrap.start(autoStartDisabledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            assertNotNull(bootstrap.getGraphEntry(), "graph entry must be built by start()");
            assertNotNull(bootstrap.getGraphEntry().getGlobalActor(), "global actor must be provided by the graph");
            assertTrue(bootstrap.getGraphEntry().getGlobalActor().isRunning(), "global actor must be started");
            assertNotNull(bootstrap.getGraphEntry().getServerManager(), "server manager must be provided by the graph");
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

    /** S6：关闭网络自动启动 SHALL 仍完成装配，但 SHALL NOT 绑定端口。 */
    @Test
    void scenarioS6_autoStartDisabledDoesNotBind() throws Exception {
        BalanceRuntimeBootstrap bootstrap = bootstrap();
        bootstrap.start(autoStartDisabledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            assertNotNull(bootstrap.getNettyServer(), "netty server must be configured by start()");
            Field portField = VirtualThreadNettyServer.class.getDeclaredField("port");
            portField.setAccessible(true);
            assertEquals(7001, portField.get(bootstrap.getNettyServer()),
                "port must be injected from config by configure()");
            Field channelField = VirtualThreadNettyServer.class.getDeclaredField("serverChannel");
            channelField.setAccessible(true);
            assertNull(channelField.get(bootstrap.getNettyServer()),
                "no TCP channel may be bound when auto-start is disabled");
        } finally {
            bootstrap.close();
        }
    }

    /** 构造装配入口，服务发现与注册使用 mock，SHALL NOT 真连 Nacos。 */
    private static BalanceRuntimeBootstrap bootstrap() throws Exception {
        ServiceDiscovery discovery = mock(ServiceDiscovery.class);
        when(discovery.getHealthyInstances(anyString())).thenReturn(Collections.emptyList());
        return new BalanceRuntimeBootstrap(discovery, mock(ServiceRegistry.class),
            new DeploymentModeFactory(new ProcessConfigFactoryDao()));
    }

    /** 构造关闭网络自动启动的配置快照，其余键走显式默认值。 */
    private static ServerConfig autoStartDisabledConfig() {
        return new ServerConfig(Map.of("lastwar.netty.auto-start", "false"));
    }
}
