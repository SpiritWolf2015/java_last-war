package com.gzc.just.play.last.war.gateserver.bootstrap;

import java.util.List;
import java.util.Set;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.HandlerCollectionContribution;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig;
import com.gzc.just.play.last.war.gateserver.config.GateServerDeserializerConfig;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.gateserver.di.DaggerGateRootComponent;
import com.gzc.just.play.last.war.gateserver.di.GateProcessSingletonSeed;
import com.gzc.just.play.last.war.gateserver.di.GateRootComponent;
import com.gzc.just.play.last.war.gateserver.global.GateGlobalActorRuntime;

/**
 * 网关服启动壳的图入口：在 Spring 容器装配完成后一次性构建编译期 DI 图并启动全局 actor。
 *
 * <p>沿用批次 7 的 seed 过渡态：由启动壳把连接基础设施对象与现有连接组件一次性传入图，
 * 业务类注解清除留 8.2d。TCP bind 与 Nacos 注册仍由 {@code VirtualThreadNettyServer}
 * 既有流程承担，本类不重复拉起；SHALL NOT 向图传入 {@code ApplicationContext}，
 * SHALL NOT 容器反查。
 *
 * <p><b>线程归属裁定（批次 8.2c-5）</b>：C++ GateServer 是单主线程
 * {@code CGSKernel::MainLoop()}，每 100ms 触发全局 {@code OnHeartBeat}；
 * {@code GSKernel_UIThread.cpp} 为注释掉的死代码、{@code GSConsole} 是独立进程，
 * Java 侧无对应项（D7.1）。Java 的 Netty boss/worker、每连接 {@code ServerSession}
 * 虚拟线程、{@code ServerConnectionManager} 的 30s {@code server-conn-scheduler} 与共享
 * {@code EventLoopGroup}、{@code GateServerConnector} 都属于网络 / 连接基础设施线程，
 * 对齐 C++ 的网络线程与主线程分工，SHALL NOT 收进全局 actor 的单线程命令队列
 * （连接 I/O 与阻塞等待会停摆整条线程）。全局 actor 的 100ms tick 是**新增的主循环心跳**，
 * 不替代它们；{@code CheckCSConnect} / {@code CheckSSConnect} / {@code ChechUserToken} /
 * {@code ReportGsInfo} 四项语义收敛留后续子批。本类 SHALL NOT 持有
 * {@code ExecutorService} / {@code EventLoopGroup}。
 */
@Component
public class GateProcessGraphEntry implements HandlerCollectionContribution, DeserializerConfigContribution {

    private static final Logger LOGGER = LoggerFactory.getLogger(GateProcessGraphEntry.class);

    private final List<SimpleMessageHandler> springHandlers;

    private Set<SimpleMessageHandler> handlers = Set.of();

    private final ServerConnectionManager serverConnectionManager;

    private final GateServerConnector gateServerConnector;

    private GateGlobalActorRuntime globalActor;

    /**
     * 构造图入口。
     *
     * @param serverConnectionManager GateServer 角色专属的服务器间连接管理器
     * @param gateServerConnector GateServer 连接组件
     */
    public GateProcessGraphEntry(
        @Qualifier(GateConnectionManagerConfig.BEAN_NAME) ServerConnectionManager serverConnectionManager,
        GateServerConnector gateServerConnector, List<SimpleMessageHandler> springHandlers) {
        this.serverConnectionManager = serverConnectionManager;
        this.gateServerConnector = gateServerConnector;
        this.springHandlers = springHandlers;
    }

    /** 构建根组件并启动带 100ms 全局心跳的全局 actor。 */
    @PostConstruct
    public void initializeGraph() {
        GateProcessSingletonSeed seed = new GateProcessSingletonSeed(serverConnectionManager, gateServerConnector);
        GateRootComponent component = DaggerGateRootComponent.builder()
            .singletonSeed(seed)
            .springHandlers(springHandlers)
            .build();
        globalActor = component.globalActor();
        handlers = component.handlers();
        globalActor.start();
        LOGGER.info("Gate process graph initialized: tickIntervalMillis={}, globalActor={}",
            GateGlobalActorRuntime.TICK_INTERVAL_MILLIS, globalActor.getClass().getSimpleName());
    }

    /** 停止全局 actor。 */
    @PreDestroy
    public void shutdownGraph() {
        if (globalActor != null) {
            globalActor.shutdown();
        }
    }

    /**
     * 查询当前由图持有的全局 actor。
     *
     * @return 全局 actor，图未初始化时返回 null
     */
    GateGlobalActorRuntime getGlobalActor() {
        return globalActor;
    }

    @Override
    public Set<SimpleMessageHandler> handlers() {
        return handlers;
    }

    /** 贡献本服的反序列化配置源（8.2d-2-4c，替代 @Component 扫描）。 */
    @Override
    public Set<DeserializerConfigSource> configs() {
        return Set.of(new GateServerDeserializerConfig());
    }
}
