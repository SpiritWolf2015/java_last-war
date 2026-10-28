package com.gzc.just.play.last.war.common.share.distributed;

import com.gzc.just.play.last.war.common.service.ServerRegistryService;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 负载均衡器
 * 把请求分发到多个服务器实例上
 */
@Component
public class LoadBalancer {
    
    private static final Logger log = LoggerFactory.getLogger(LoadBalancer.class);
    
    private final ServerRegistryService serverRegistryService;
    
    // 负载均衡轮询计数器
    private final AtomicInteger roundRobinCounter = new AtomicInteger(0);
    
    public LoadBalancer(ServerRegistryService serverRegistryService) {
        this.serverRegistryService = serverRegistryService;
    }
    
    /**
     * 随机选择一个实例
     * @param serviceName 服务名
     * @return 选中的实例
     */
    public ServiceInstance chooseRandom(String serviceName) {
        List<ServiceInstance> instances = serverRegistryService.getInstances(serviceName);
        if (instances == null || instances.isEmpty()) {
            log.warn("No available instances for service: {}", serviceName);
            return null;
        }
        
        int index = ThreadLocalRandom.current().nextInt(instances.size());
        ServiceInstance instance = instances.get(index);
        log.debug("Chose instance {} for service {} using random algorithm", 
                 instance.getHost() + ":" + instance.getPort(), serviceName);
        return instance;
    }
    
    /**
     * 使用轮询算法选择实例
     * @param serviceName 服务名
     * @return 选中的实例
     */
    public ServiceInstance chooseRoundRobin(String serviceName) {
        List<ServiceInstance> instances = serverRegistryService.getInstances(serviceName);
        if (instances == null || instances.isEmpty()) {
            log.warn("No available instances for service: {}", serviceName);
            return null;
        }
        
        int index = roundRobinCounter.getAndIncrement() % instances.size();
        ServiceInstance instance = instances.get(index);
        log.debug("Chose instance {} for service {} using round-robin algorithm", 
                 instance.getHost() + ":" + instance.getPort(), serviceName);
        return instance;
    }
    
    /**
     * 按负载选择实例
     * @param serviceName 服务名
     * @return 选中的实例
     */
    public ServiceInstance chooseByLoad(String serviceName) {
        List<ServiceInstance> instances = serverRegistryService.getInstances(serviceName);
        if (instances == null || instances.isEmpty()) {
            log.warn("No available instances for service: {}", serviceName);
            return null;
        }
        
        // 选择负载最低的实例
        ServiceInstance chosen = instances.stream()
                .min((i1, i2) -> {
                    double load1 = i1.getLoadInfo().getLoadFactor();
                    double load2 = i2.getLoadInfo().getLoadFactor();
                    return Double.compare(load1, load2);
                })
                .orElse(null);
                
        if (chosen != null) {
            log.debug("Chose instance {} for service {} using load-based algorithm", 
                     chosen.getHost() + ":" + chosen.getPort(), serviceName);
        }
        
        return chosen;
    }
    
    /**
     * 获取所有服务器实例
     * @param serviceName 服务名
     * @return 全部服务器实例
     */
    public List<ServiceInstance> getInstances(String serviceName) {
        return serverRegistryService.getAllServerInfo().values().stream()
                .filter(info -> serviceName.equals(info.getServiceName()))
                .map(info -> {
                    ServiceInstance instance = new ServiceInstance();
                    instance.setInstanceId(info.getServerId());
                    instance.setServiceName(info.getServiceName());
                    instance.setHost(info.getHost());
                    instance.setPort(info.getPort());
                    return instance;
                })
                .toList();
    }
}