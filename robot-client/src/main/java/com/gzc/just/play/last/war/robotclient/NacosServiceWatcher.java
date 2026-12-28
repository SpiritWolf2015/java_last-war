package com.gzc.just.play.last.war.robotclient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.robotclient.global.RobotCommandSink;

/**
 * Nacos 服务发现监听器
 *
 * 目标：机器人客户端不再通过配置 sleep / 静态 host:port 盲连。
 * 统一依赖 Nacos，且只在实例 metadata 中 tcpReady=true 后才允许发起 TCP 连接。
 *
 * <p>实例表与启动标志由唯一 {@code vt-robot-global-actor-} 命令通道串行读写：
 * Nacos 订阅回调 / 启动线程 / 关闭线程只投递具名命令；等待就绪改 tick 驱动任务 + 窄回调，
 * SHALL NOT 保留 {@code synchronized} / {@code wait} / {@code notifyAll}（design D7.3）。
 */
@Singleton
public class NacosServiceWatcher implements ProcessService, NacosWatcherStateSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(NacosServiceWatcher.class);

    ServiceDiscovery serviceDiscovery;

    /** 由图构造的默认实例，服务发现客户端由装配入口经 configure 注入。 */
    @Inject
    public NacosServiceWatcher() {
    }

    /**
     * key: serviceName（服务名）
     * value: tcpReady 的实例列表（已做排序，保证选择稳定），仅由全局 actor 线程读写
     */
    private final Map<String, List<ServiceInstance>> readyInstances = new HashMap<>();

    /** 启动标志，仅由全局 actor 线程读写。 */
    private boolean started = false;

    /** 命令投递通道，由图入口在 start() 之前注入。 */
    private ProcessStateChannel stateChannel;

    /** tick 驱动注册通道，由图入口在 start() 之前注入。 */
    private RobotCommandSink tickSink;

    /** 显式注入服务发现客户端，由装配入口调用。 */
    public void configure(ServiceDiscovery serviceDiscovery) {
        this.serviceDiscovery = serviceDiscovery;
    }

    /** 由图入口注入唯一 owner 命令通道与 tick 驱动通道。 */
    public void configureStateChannel(ProcessStateChannel stateChannel, RobotCommandSink tickSink) {
        this.stateChannel = stateChannel;
        this.tickSink = tickSink;
    }

    public void start() {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：启动线程 → robot 全局 actor
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new StartWatcherCommand(this));
    }

    @Override
    public void startInOwnerThread() {
        if (started) {
            LOGGER.warn("NacosServiceWatcher is already started");
            return;
        }
        started = true;

        try {
            subscribeAndRefresh(RobotClientConsts.SERVICE_LOGIN);
            subscribeAndRefresh(RobotClientConsts.SERVICE_GATE);
            subscribeAndRefresh(RobotClientConsts.SERVICE_BALANCE);
            LOGGER.info("NacosServiceWatcher started, subscribed to: {}, {}, {}",
                RobotClientConsts.SERVICE_LOGIN, RobotClientConsts.SERVICE_GATE,
                RobotClientConsts.SERVICE_BALANCE);
        } catch (Exception e) {
            started = false;
            throw new IllegalStateException("Failed to start NacosServiceWatcher", e);
        }
    }

    public void stop() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new StopWatcherCommand(this));
    }

    @Override
    public void stopInOwnerThread() {
        if (!started) {
            return;
        }
        started = false;

        try {
            unsubscribeQuietly(RobotClientConsts.SERVICE_LOGIN);
            unsubscribeQuietly(RobotClientConsts.SERVICE_GATE);
            unsubscribeQuietly(RobotClientConsts.SERVICE_BALANCE);
        } finally {
            readyInstances.clear();
        }

        LOGGER.info("NacosServiceWatcher stopped");
    }

    /**
     * 等待服务出现 tcpReady 实例，结果经窄回调由 owner 线程发布。
     *
     * @param serviceName 服务名
     * @param timeoutMs 等待超时（毫秒）
     * @param observer 结果回调，超时收到 null
     */
    public void awaitTcpReady(String serviceName, long timeoutMs, Consumer<ServiceInstance> observer) {
        if (timeoutMs <= 0) {
            throw new IllegalArgumentException("timeoutMs must be > 0");
        }
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new AwaitTcpReadyCommand(this, serviceName, timeoutMs, observer));
    }

    @Override
    public void awaitTcpReadyInOwnerThread(String serviceName, long timeoutMs,
        Consumer<ServiceInstance> observer) {
        if (!started) {
            throw new IllegalStateException("NacosServiceWatcher is not started");
        }
        ServiceInstance current = firstReadyInOwnerThread(serviceName);
        if (current != null) {
            observer.accept(current);
            return;
        }
        long deadline = System.currentTimeMillis() + timeoutMs;
        // 等待任务按 1000ms 周期由全局 actor tick 按时间判断，SHALL NOT 保留 sleep 循环
        tickSink.registerPeriodicTask(1000L,
            new AwaitTcpReadyTickTask(this, serviceName, deadline, observer));
    }

    /**
     * 查询服务器地址快照，仅由 robot 全局 actor 线程调用。
     * @param observer 快照回调
     */
    public void queryServerEndpoints(Consumer<ServerEndpointSnapshot> observer) {
        observer.accept(endpointsInOwnerThread());
    }

    @Override
    public ServerEndpointSnapshot endpointsInOwnerThread() {
        ServiceInstance login = requireFirstReady(RobotClientConsts.SERVICE_LOGIN);
        ServiceInstance gate = requireFirstReady(RobotClientConsts.SERVICE_GATE);
        return new ServerEndpointSnapshot(login.getHost(), login.getPort(), gate.getHost(), gate.getPort());
    }

    private void subscribeAndRefresh(String serviceName) throws Exception {
        Objects.requireNonNull(serviceName, "serviceName");

        serviceDiscovery.subscribe(serviceName, new InstanceUpdateListener(this, serviceName));

        // 立即拉一次健康实例，避免首次订阅但无回调时无法启动
        List<ServiceInstance> healthy = serviceDiscovery.getHealthyInstances(serviceName);
        onInstancesUpdateInOwnerThread(serviceName, healthy == null ? List.of() : healthy);
    }

    private void unsubscribeQuietly(String serviceName) {
        try {
            serviceDiscovery.unsubscribe(serviceName);
        } catch (Exception e) {
            LOGGER.debug("Failed to unsubscribe service {}: {}", serviceName, e.getMessage());
        }
    }

    /** 订阅回调只投递具名命令，SHALL NOT 就地写实例表。 */
    void onInstancesUpdate(String serviceName, List<ServiceInstance> instances) {
        stateChannel.submit(ThreadDispatchRoute.PROCESS_TO_IO,
            new InstancesUpdateCommand(this, serviceName,
                instances == null ? List.of() : List.copyOf(instances)));
    }

    @Override
    public void onInstancesUpdateInOwnerThread(String serviceName, List<ServiceInstance> instances) {
        if (!started) {
            return;
        }

        List<ServiceInstance> ready = new ArrayList<>();
        List<ServiceInstance> source = instances == null ? List.<ServiceInstance>of() : instances;
        for (ServiceInstance instance : source) {
            if (isTcpReady(instance)) {
                ready.add(instance);
            }
        }
        ready.sort(new ServiceInstanceIdComparator());

        readyInstances.put(serviceName, ready);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Service {} tcpReady instances updated: count={}", serviceName, ready.size());
        }
    }

    private boolean isTcpReady(ServiceInstance instance) {
        if (instance == null) {
            return false;
        }
        String tcpReady = instance.getMetadata("tcpReady");
        return "true".equalsIgnoreCase(tcpReady);
    }

    /** 在 owner 线程内读取首个就绪实例。 */
    ServiceInstance firstReadyInOwnerThread(String serviceName) {
        List<ServiceInstance> list = readyInstances.get(serviceName);
        if (list == null || list.isEmpty()) {
            return null;
        }
        return list.get(0);
    }

    private ServiceInstance requireFirstReady(String serviceName) {
        ServiceInstance instance = firstReadyInOwnerThread(serviceName);
        if (instance == null) {
            throw new IllegalStateException("No tcpReady instances currently available for service: " + serviceName);
        }
        return instance;
    }
}
