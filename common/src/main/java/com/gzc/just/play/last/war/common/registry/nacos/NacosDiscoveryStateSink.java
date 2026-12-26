package com.gzc.just.play.last.war.common.registry.nacos;

import java.util.List;
import java.util.function.Consumer;

import com.alibaba.nacos.api.exception.NacosException;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** Nacos 订阅状态在单 owner 线程内的窄接口：命令只依赖本接口，SHALL NOT 持有进程级状态对象。 */
public interface NacosDiscoveryStateSink {

    /** 在 owner 线程内登记业务订阅者并按需注册底层 Nacos 监听器。 */
    void subscribeInOwnerThread(String serviceName, Consumer<List<ServiceInstance>> listener) throws NacosException;

    /** 在 owner 线程内注销底层监听器并清空业务订阅者。 */
    void unsubscribeInOwnerThread(String serviceName) throws NacosException;

    /** 在 owner 线程内把实例变更扇出给业务订阅者。 */
    void dispatchInstancesInOwnerThread(String serviceName, List<ServiceInstance> instances);

    /** 在 owner 线程内取消全部订阅并关闭 NamingService。 */
    void closeInOwnerThread();
}
