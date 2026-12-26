package com.gzc.just.play.last.war.robotclient;

import java.util.List;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** Nacos 监听器状态在单 owner 线程内的窄接口：命令只依赖本接口。 */
public interface NacosWatcherStateSink {

    /** 在 owner 线程内启动订阅与首次刷新。 */
    void startInOwnerThread();

    /** 在 owner 线程内停止订阅并清空状态。 */
    void stopInOwnerThread();

    /** 在 owner 线程内更新 tcpReady 实例表。 */
    void onInstancesUpdateInOwnerThread(String serviceName, List<ServiceInstance> instances);

    /** 在 owner 线程内判定就绪或注册 tick 驱动的等待任务。 */
    void awaitTcpReadyInOwnerThread(String serviceName, long timeoutMs, Consumer<ServiceInstance> observer);

    /** 在 owner 线程内读取地址快照。 */
    ServerEndpointSnapshot endpointsInOwnerThread();
}
