package com.gzc.just.play.last.war.robotclient.bootstrap;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.HandlerCollectionContribution;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.config.RobotClientDeserializerConfig;
import com.gzc.just.play.last.war.robotclient.di.DaggerRobotRootComponent;
import com.gzc.just.play.last.war.robotclient.di.RobotProcessSingletonSeed;
import com.gzc.just.play.last.war.robotclient.di.RobotRootComponent;
import com.gzc.just.play.last.war.robotclient.global.RobotActorConsts;
import com.gzc.just.play.last.war.robotclient.global.RobotGlobalActorRuntime;

/**
 * 机器人客户端启动壳的图入口：由 {@code RobotRuntimeBootstrap} 显式调用，一次性构建编译期 DI 图并启动全局 actor。
 *
 * <p>沿用批次 7 的 seed 过渡态：由启动壳把配置值、外部客户端对象与现有进程级对象一次性传入图，
 * 业务类注解清除留 8.2d。SHALL NOT 向图传入 {@code ApplicationContext}，SHALL NOT 容器反查。
 *
 * <p><b>执行器归属裁定（批次 8.2c-4）</b>：C++ Robot 是单主线程
 * {@code while(true){ pNetMgr->Update(); gRobotMgr->Update(curTime, delta); Sleep(1); }}，
 * {@code CRobotMgr::Update} 遍历每个 robot 的 {@code OnHeartBeat}，**无任何独立线程**。
 * Java 的 {@code robot-client-scheduler}（30/60/30s 定时）、{@code robot-client}（异步重连）与
 * 每机器人 {@code asyncExecutor}（5s {@code Thread.sleep} 心跳循环）都是该主循环的分散版，
 * 按 D7.3 判定 3 SHALL 收敛为全局 actor 的 tick 驱动（去掉 sleep 循环、定时任务改按时间判断）。
 * 但长期 {@code Thread.sleep} 循环 SHALL NOT 直接塞进单线程命令队列（会停摆整条线程）。
 * change {@code converge-framework-thread-model} 起三类执行器已收敛为全局 actor 的 tick 驱动
 * （定时任务改按时间判断、重连改 tick 驱动状态机、去掉 Thread.sleep 循环），
 * 本类 SHALL NOT 持有 {@code ExecutorService}。
 *
 * <p><b>8.2b-2b</b>：实现 {@link HandlerCollectionContribution}，把图构造的 21 个 handler
 * 贡献给 common 唯一装配点；图未初始化（含客户端禁用）时返回空集，由装配点回退到容器收集。
 */
public class RobotProcessGraphEntry implements HandlerCollectionContribution, DeserializerConfigContribution {

    private static final Logger LOGGER = LoggerFactory.getLogger(RobotProcessGraphEntry.class);

    private final RobotClientProperties properties;

    private final NacosServiceWatcher nacosServiceWatcher;

    private final RobotClientManager robotClientManager;

    private RobotGlobalActorRuntime globalActor;

    private Set<SimpleMessageHandler> handlers = Set.of();

    /**
     * 构造图入口。
     *
     * @param properties 机器人客户端配置值对象
     * @param nacosServiceWatcher Nacos 服务发现外部客户端
     * @param robotClientManager 机器人客户端业务状态中心
     */
    public RobotProcessGraphEntry(RobotClientProperties properties, NacosServiceWatcher nacosServiceWatcher,
        RobotClientManager robotClientManager) {
        this.properties = properties;
        this.nacosServiceWatcher = nacosServiceWatcher;
        this.robotClientManager = robotClientManager;
    }

    /** 构建根组件并启动全局 actor（禁用时跳过），由启动壳显式调用。 */
    public void initializeGraph() {
        if (!properties.isEnabled()) {
            LOGGER.info("Robot client is disabled, skipping graph initialization");
            return;
        }
        RobotProcessSingletonSeed seed = new RobotProcessSingletonSeed(properties, nacosServiceWatcher,
            robotClientManager);
        RobotRootComponent component = DaggerRobotRootComponent.builder()
            .singletonSeed(seed)
            .build();
        globalActor = component.globalActor();
        handlers = component.handlers();
        // 单 owner 命令通道 SHALL 在 start() 之前注入，manager.initialize() 经命令注册定时任务
        robotClientManager.setGlobalActor(globalActor);
        // 每个 NettyRobotClient 的状态同属该全局 actor，注入 SHALL 在 start() 之前完成
        robotClientManager.configureStateChannel(globalActor, globalActor);
        // NacosServiceWatcher 的状态同属该全局 actor，注入通道 SHALL 在 start() 之前完成
        nacosServiceWatcher.configureStateChannel(globalActor, globalActor);
        globalActor.start();
        LOGGER.info("Robot process graph initialized: tickIntervalMillis={}, globalActor={}, handlers={}",
            RobotActorConsts.TICK_INTERVAL_MILLIS, globalActor.getClass().getSimpleName(),
            handlers.size());
    }

    /** 停止全局 actor，由启动壳关闭时显式调用。 */
    public void shutdownGraph() {
        if (globalActor != null) {
            globalActor.shutdown();
        }
        handlers = Set.of();
    }

    /**
     * 查询当前由图持有的全局 actor。
     *
     * @return 全局 actor，图未初始化或客户端禁用时返回 null
     */
    RobotGlobalActorRuntime getGlobalActor() {
        return globalActor;
    }

    @Override
    public Set<SimpleMessageHandler> handlers() {
        return handlers;
    }

    /** 贡献本服的反序列化配置源（8.2d-2-4c，替代 @Component 扫描）。 */
    @Override
    public Set<DeserializerConfigSource> configs() {
        return Set.of(new RobotClientDeserializerConfig());
    }
}
