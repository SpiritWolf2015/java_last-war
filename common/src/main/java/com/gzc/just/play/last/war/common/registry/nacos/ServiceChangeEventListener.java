package com.gzc.just.play.last.war.common.registry.nacos;

import java.util.List;

import com.alibaba.nacos.api.naming.listener.Event;
import com.alibaba.nacos.api.naming.listener.EventListener;
import com.alibaba.nacos.api.naming.listener.NamingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** Nacos 服务变更监听器：把实例列表转换后扇出给所有业务 consumer。 */
public class ServiceChangeEventListener implements EventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ServiceChangeEventListener.class);

    private final NacosServiceDiscovery host;
    private final String serviceName;

    /**
     * 构造监听器。
     *
     * @param host 服务发现宿主
     * @param serviceName 服务名
     */
    public ServiceChangeEventListener(NacosServiceDiscovery host, String serviceName) {
        this.host = host;
        this.serviceName = serviceName;
    }

    @Override
    public void onEvent(Event event) {
        if (!(event instanceof NamingEvent)) {
            return;
        }
        NamingEvent namingEvent = (NamingEvent) event;
        List<ServiceInstance> instances = host.convertInstances(namingEvent.getInstances());
        host.dispatchInstances(serviceName, instances);
        LOGGER.debug("Service {} instances updated: count={}", serviceName, instances.size());
    }
}
