package com.gzc.just.play.last.war.balanceserver.manager;

import java.util.List;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/**
 * 服务视图刷新在进程全局 actor 线程内的窄接口：命令只依赖本接口，SHALL NOT 直接依赖进程级编排服务。
 */
public interface ServerViewRefreshSink {

    /** 在 owner 线程内刷新指定服务的实例视图。 */
    void refreshServers(String serviceName, List<ServiceInstance> instances);
}
