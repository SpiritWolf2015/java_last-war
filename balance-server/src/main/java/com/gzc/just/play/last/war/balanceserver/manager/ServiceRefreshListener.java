package com.gzc.just.play.last.war.balanceserver.manager;

import java.util.List;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** Nacos 服务变更监听器：把原本的 lambda 改写为具名顶层类，满足 JVM 热更友好规范 H2。 */
public class ServiceRefreshListener implements Consumer<List<ServiceInstance>> {

    private final ServerViewRefreshSink sink;

    private final String serviceName;

    private final GlobalActorCommandSink commandSink;

    /**
     * 构造监听器。
     *
     * @param sink 服务视图刷新窄接口
     * @param serviceName 订阅的服务名
     * @param commandSink 进程全局 actor 命令投递窄接口
     */
    public ServiceRefreshListener(ServerViewRefreshSink sink, String serviceName,
        GlobalActorCommandSink commandSink) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.commandSink = commandSink;
    }

    @Override
    public void accept(List<ServiceInstance> instances) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：Nacos 订阅回调线程经 I/O 边界刷新服务器列表
        commandSink.submit(ThreadDispatchRoute.PROCESS_TO_IO, new RefreshServersCommand(sink, serviceName, instances));
    }
}
