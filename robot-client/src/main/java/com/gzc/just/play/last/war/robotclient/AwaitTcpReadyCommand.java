package com.gzc.just.play.last.war.robotclient;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** tcpReady 等待命令：把启动线程的等待判定收口到 robot 全局 actor 的 tick 驱动。 */
public class AwaitTcpReadyCommand implements ProcessGlobalCommand {

    private final NacosWatcherStateSink sink;

    private final String serviceName;

    private final long timeoutMs;

    private final Consumer<ServiceInstance> observer;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param serviceName 服务名
     * @param timeoutMs 等待超时（毫秒）
     * @param observer 结果回调
     */
    public AwaitTcpReadyCommand(NacosWatcherStateSink sink, String serviceName, long timeoutMs,
        Consumer<ServiceInstance> observer) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.timeoutMs = timeoutMs;
        this.observer = observer;
    }

    @Override
    public void execute() {
        sink.awaitTcpReadyInOwnerThread(serviceName, timeoutMs, observer);
    }
}
