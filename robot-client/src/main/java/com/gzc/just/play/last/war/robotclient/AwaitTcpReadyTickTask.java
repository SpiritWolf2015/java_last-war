package com.gzc.just.play.last.war.robotclient;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** tcpReady 等待的 tick 驱动任务：按时间判断，SHALL NOT 保留 Thread.sleep 循环或 wait/notify。 */
public class AwaitTcpReadyTickTask implements Runnable {

    private final NacosServiceWatcher watcher;

    private final String serviceName;

    private final long deadline;

    private final Consumer<ServiceInstance> observer;

    private boolean done;

    /**
     * @param watcher 状态宿主
     * @param serviceName 服务名
     * @param deadline 超时时间戳（毫秒）
     * @param observer 结果回调
     */
    public AwaitTcpReadyTickTask(NacosServiceWatcher watcher, String serviceName, long deadline,
        Consumer<ServiceInstance> observer) {
        this.watcher = watcher;
        this.serviceName = serviceName;
        this.deadline = deadline;
        this.observer = observer;
        this.done = false;
    }

    @Override
    public void run() {
        if (done) {
            return;
        }
        ServiceInstance current = watcher.firstReadyInOwnerThread(serviceName);
        if (current != null) {
            done = true;
            observer.accept(current);
        } else if (System.currentTimeMillis() >= deadline) {
            done = true;
            observer.accept(null);
        }
    }
}
