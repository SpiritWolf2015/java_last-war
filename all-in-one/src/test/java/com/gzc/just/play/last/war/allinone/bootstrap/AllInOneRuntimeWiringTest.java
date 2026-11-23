package com.gzc.just.play.last.war.allinone.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.allinone.AllInOneApplication;
import com.gzc.just.play.last.war.allinone.config.AllInOneConfiguration;
import com.gzc.just.play.last.war.allinone.listener.AllInOneStartupListener;
import com.gzc.just.play.last.war.allinone.orchestration.ServerHealthChecker;
import com.gzc.just.play.last.war.allinone.orchestration.ServerState;
import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;
import com.gzc.just.play.last.war.allinone.orchestration.ServerType;
import com.gzc.just.play.last.war.allinone.robot.AllInOneRobotConfig;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;

/**
 * 运行时编排接线门禁（wire-runtime-assembly 子批 3 · all-in-one）。
 *
 * <p>对应 spec delta 的 S4 / S5 / S6：启动全链路可达、生命周期回调显式化、网络开关可控。
 * all-in-one 按拓扑序构造并注册 5 个子服装配入口；可控门禁以
 * {@code lastwar.netty.auto-start=false} 只验证编排链路，不真 bind / 不真连 Nacos /
 * 不起健康巡检，属可控门禁。
 */
@DisplayName("All-in-One：运行时编排接线门禁")
class AllInOneRuntimeWiringTest {

    private static final List<Class<?>> WIRED_CLASSES = List.of(
        ServerStateManager.class,
        ServerHealthChecker.class,
        AllInOneRobotConfig.class,
        AllInOneStartupListener.class,
        AllInOneConfiguration.class,
        AllInOneApplication.class,
        AllInOneShutdownTask.class,
        AllInOneRuntimeBootstrap.class);

    /** S4：启动 SHALL 按拓扑序构造 5 个子服、注册 bean 并把状态推进到 RUNNING。 */
    @Test
    void scenarioS4_startBuildsOrchestrationGraph() {
        AllInOneRuntimeBootstrap bootstrap = new AllInOneRuntimeBootstrap();
        bootstrap.start(controlledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            for (ServerType type : ServerType.values()) {
                assertNotNull(bootstrap.getStateManager().getServerBean(type),
                    type.getName() + " bean must be registered by start()");
                assertEquals(ServerState.RUNNING, bootstrap.getStateManager().getServerState(type),
                    type.getName() + " must reach RUNNING after startup");
            }
            assertEquals(ServerType.values().length, bootstrap.getRuntimeBootstraps().size(),
                "all core servers must be constructed in startup order");
        } finally {
            bootstrap.close();
        }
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

    /** S6：关闭网络自动启动 SHALL 仍完成编排，且不拉起健康巡检 / 不真启动子服。 */
    @Test
    void scenarioS6_autoStartDisabledDoesNotBind() {
        AllInOneRuntimeBootstrap bootstrap = new AllInOneRuntimeBootstrap();
        bootstrap.start(controlledConfig(), DeploymentMode.ALL_IN_ONE);
        try {
            assertFalse(bootstrap.isAutoStartEnabled(), "auto-start must be disabled by config");
            assertFalse(bootstrap.getHealthChecker().isRunning(),
                "health checker must not run when auto-start is disabled");
            assertEquals(ServerType.values().length, bootstrap.getRuntimeBootstraps().size(),
                "orchestration graph must still be built when auto-start is disabled");
        } finally {
            bootstrap.close();
        }
    }

    /** 构造可控配置快照：关闭网络自动启动，只跑编排链路、不真连外部服务。 */
    private static ServerConfig controlledConfig() {
        return new ServerConfig(Map.of("lastwar.netty.auto-start", "false"));
    }
}
