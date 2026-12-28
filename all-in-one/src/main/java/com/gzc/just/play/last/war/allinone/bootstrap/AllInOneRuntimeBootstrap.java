package com.gzc.just.play.last.war.allinone.bootstrap;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.allinone.config.AllInOneConfiguration;
import com.gzc.just.play.last.war.allinone.listener.AllInOneStartupListener;
import com.gzc.just.play.last.war.allinone.orchestration.ServerDependencyGraph;
import com.gzc.just.play.last.war.allinone.orchestration.ServerHealthChecker;
import com.gzc.just.play.last.war.allinone.orchestration.ServerState;
import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;
import com.gzc.just.play.last.war.allinone.orchestration.ServerType;
import com.gzc.just.play.last.war.allinone.robot.AllInOneRobotConfig;
import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceRuntimeBootstrap;
import com.gzc.just.play.last.war.centralserver.bootstrap.CentralRuntimeBootstrap;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.DeploymentModeFactory;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.gateserver.bootstrap.GateRuntimeBootstrap;
import com.gzc.just.play.last.war.loginserver.bootstrap.LoginRuntimeBootstrap;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.config.RobotConfigApplier;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneRuntimeBootstrap;

/**
 * all-in-one 进程级显式编排入口：按依赖图拓扑序构造并注册 5 个子服装配入口。
 *
 * <p>复用 {@link AllInOneConfiguration} 的 4 个显式工厂构造编排层对象，
 * 4 处 init/close 由本类显式调用（{@code ServerStateManager.initialize()}、
 * {@code ServerHealthChecker.init()/destroy()}、{@code AllInOneRobotConfig.shutdownRobotInitExecutor()}），
 * SHALL NOT 依赖容器回调；{@code ServerHealthChecker} / {@code AllInOneRobotConfig} 的
 * 进程级依赖经 {@code configure(...)} 显式注入。
 *
 * <p>启动顺序由 {@link ServerDependencyGraph#getStartupOrder()} 驱动：按拓扑序构造各
 * {@code XxxRuntimeBootstrap}、{@code ServerStateManager.registerServerBean(...)} 注册、
 * 状态流转到 RUNNING，最后 {@link AllInOneStartupListener#onApplicationReady()} 校验
 * 「拓扑序完整 + 依赖先就绪 + 五服 bean 已注册」。
 *
 * <p><b>可控门禁与真实启动链路</b>：{@code lastwar.netty.auto-start} 默认 true 时按
 * {@link ServerDependencyGraph#getStartupOrder()} 拓扑序调用各
 * {@code RuntimeBootstrap.start(config, mode)}（bind {@code ServerConfig.xml} 的
 * {@code Xxx.server.port} 端口 + 订阅 Nacos）、拉起健康巡检与 robot 集成；false 时只构造
 * 并注册装配入口、不发起任何 TCP bind / Nacos 订阅 / 健康巡检。5 个子服的监听端口由
 * {@code ServerConfig.xml} 的 {@code Xxx.server.port} 键单一来源提供，
 * {@link ServerType#getPort()} 是其镜像，供健康巡检 TCP 连接使用；
 * {@link AllInOneRobotConfig} 的 {@link RobotClientProperties} 由 {@code RobotConfigApplier}
 * 从同一配置快照精确注入，SHALL NOT 沿用默认值。
 * CLUSTER 形态由 {@code DeploymentModeFactory} 构造 MySQL / Redis 实现。
 */
@Singleton
public class AllInOneRuntimeBootstrap implements ProcessController {

    /** 由图构造的默认实例。 */
    @Inject
    public AllInOneRuntimeBootstrap() {
    }

    private final AllInOneRuntimeComponent component = AllInOneRuntimeComponent.create();

    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneRuntimeBootstrap.class);

    private static final ServerState[] STARTUP_STATES = {
        ServerState.INITIALIZING, ServerState.INITIALIZED, ServerState.STARTING,
        ServerState.LISTENING, ServerState.CONNECTING, ServerState.CONNECTED,
        ServerState.READY, ServerState.RUNNING};

    private final AllInOneConfiguration factory = new AllInOneConfiguration();

    private final ServerConfigXml configXml = component.serverConfigXml();

    private final Map<ServerType, Object> runtimeBootstraps = new LinkedHashMap<>();

    private final DeploymentModeFactory deploymentModeFactory = component.deploymentModeFactory();

    private final RobotConfigApplier configApplier = component.robotConfigApplier();

    private DataAccessService dataAccessService;

    private UnifiedCacheService unifiedCacheService;

    private ServerDependencyGraph dependencyGraph;

    private ServerStateManager stateManager;

    private ServerHealthChecker healthChecker;

    private AllInOneStartupListener startupListener;

    private AllInOneRobotConfig robotConfig;

    private RobotClientProperties robotProperties;

    private boolean autoStart;

    /**
     * 按固定顺序完成编排装配，并按开关决定是否真启动子服。
     *
     * @param config 启动配置快照
     * @param mode 部署形态
     */
    public void start(ServerConfig config, DeploymentMode mode) {
        autoStart = configXml.boolConfig(config, "lastwar.netty.auto-start", true);
        dataAccessService = deploymentModeFactory.createDataAccess(mode, config);
        unifiedCacheService = deploymentModeFactory.createCache(mode, config);
        LOGGER.info("Starting All-in-One runtime orchestration, autoStart={}, mode={}", autoStart, mode);

        dependencyGraph = factory.serverDependencyGraph();
        stateManager = factory.serverStateManager();
        stateManager.initialize();

        healthChecker = factory.serverHealthChecker();
        healthChecker.configure(stateManager, dependencyGraph);
        startupListener = factory.allInOneStartupListener(dependencyGraph, stateManager);

        robotConfig = new AllInOneRobotConfig();
        robotProperties = component.robotClientProperties();
        configApplier.apply(config, robotProperties);
        robotConfig.configure(component.robotClientManager(), robotProperties);

        List<ServerType> startupOrder = dependencyGraph.getStartupOrder();
        for (ServerType type : startupOrder) {
            Object runtime = constructRuntime(type);
            runtimeBootstraps.put(type, runtime);
            stateManager.registerServerBean(type, runtime);
            advanceToRunning(type);
            if (autoStart) {
                startRuntime(type, runtime, config, mode);
            }
        }
        startupListener.onApplicationReady();

        if (autoStart) {
            healthChecker.init();
            robotConfig.onStartup();
        } else {
            LOGGER.info("auto-start disabled, skipping child server start / health check / robot init");
        }
        LOGGER.info("All-in-One runtime orchestration completed, servers={}", startupOrder.size());
    }

    /** 按启动的逆序显式关闭全部已接线组件。 */
    public void close() {
        LOGGER.info("Stopping All-in-One runtime orchestration");
        if (robotConfig != null) {
            robotConfig.shutdownRobotInitExecutor();
        }
        if (healthChecker != null) {
            healthChecker.destroy();
        }
        if (autoStart && dependencyGraph != null) {
            List<ServerType> order = dependencyGraph.getStartupOrder();
            for (int i = order.size() - 1; i >= 0; i--) {
                Object runtime = runtimeBootstraps.get(order.get(i));
                if (runtime != null) {
                    closeRuntime(order.get(i), runtime);
                }
            }
        }
        LOGGER.info("All-in-One runtime orchestration stopped");
    }

    /** 按 ServerType 构造对应子服装配入口，只构造不启动，SHALL NOT 用 enum-switch / lambda。 */
    private Object constructRuntime(ServerType type) {
        if (type == ServerType.LOGIN_SERVER) {
            return component.loginRuntimeBootstrap();
        }
        if (type == ServerType.BALANCE_SERVER) {
            return component.balanceRuntimeBootstrap();
        }
        if (type == ServerType.CENTRAL_SERVER) {
            return component.centralRuntimeBootstrap();
        }
        if (type == ServerType.GATE_SERVER) {
            return component.gateRuntimeBootstrap();
        }
        if (type == ServerType.SCENE_SERVER) {
            return component.sceneRuntimeBootstrap();
        }
        throw new IllegalStateException("No runtime bootstrap for server type " + type);
    }

    /** 真实启动时调用对应子服装配入口的 start。 */
    private void startRuntime(ServerType type, Object runtime, ServerConfig config, DeploymentMode mode) {
        if (type == ServerType.LOGIN_SERVER) {
            ((LoginRuntimeBootstrap) runtime).start(config, mode);
        } else if (type == ServerType.BALANCE_SERVER) {
            ((BalanceRuntimeBootstrap) runtime).start(config, mode);
        } else if (type == ServerType.CENTRAL_SERVER) {
            ((CentralRuntimeBootstrap) runtime).start(config, mode);
        } else if (type == ServerType.GATE_SERVER) {
            ((GateRuntimeBootstrap) runtime).start(config, mode);
        } else if (type == ServerType.SCENE_SERVER) {
            ((SceneRuntimeBootstrap) runtime).start(config, mode);
        }
    }

    /** 真实关闭时调用对应子服装配入口的 close。 */
    private void closeRuntime(ServerType type, Object runtime) {
        if (type == ServerType.LOGIN_SERVER) {
            ((LoginRuntimeBootstrap) runtime).close();
        } else if (type == ServerType.BALANCE_SERVER) {
            ((BalanceRuntimeBootstrap) runtime).close();
        } else if (type == ServerType.CENTRAL_SERVER) {
            ((CentralRuntimeBootstrap) runtime).close();
        } else if (type == ServerType.GATE_SERVER) {
            ((GateRuntimeBootstrap) runtime).close();
        } else if (type == ServerType.SCENE_SERVER) {
            ((SceneRuntimeBootstrap) runtime).close();
        }
    }

    /** 按状态机合法转换把单个服务器从 UNINITIALIZED 推进到 RUNNING。 */
    private void advanceToRunning(ServerType type) {
        for (ServerState state : STARTUP_STATES) {
            stateManager.updateServerState(type, state);
        }
    }

    /** 查询状态管理器，供装配门禁断言使用。 */
    ServerStateManager getStateManager() {
        return stateManager;
    }

    /** 查询健康检查器，供装配门禁断言使用。 */
    ServerHealthChecker getHealthChecker() {
        return healthChecker;
    }

    /** 查询已注册的子服装配入口，供装配门禁断言使用。 */
    Map<ServerType, Object> getRuntimeBootstraps() {
        return runtimeBootstraps;
    }

    /** 查询网络自动启动开关，供装配门禁断言使用。 */
    boolean isAutoStartEnabled() {
        return autoStart;
    }

    /** 查询已精确注入的机器人配置值对象，供装配门禁断言使用。 */
    RobotClientProperties getRobotProperties() {
        return robotProperties;
    }
}
