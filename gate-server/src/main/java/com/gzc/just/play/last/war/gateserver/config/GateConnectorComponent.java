package com.gzc.just.play.last.war.gateserver.config;

import javax.inject.Named;
import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;

/**
 * Gate 连接器的编译期子图：角色专属连接管理器经 {@code @BindsInstance} 提供，
 * 显式工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface GateConnectorComponent {

    /** 获取由图构造的 Gate 连接器。 */
    GateServerConnector gateServerConnector();

    /** 构建器：角色专属连接管理器由装配入口提供。 */
    @Component.Builder
    interface Builder {
        /** 绑定 Gate 角色专属连接管理器。 */
        @BindsInstance
        Builder connectionManager(@Named(GateConnectionManagerConfig.BEAN_NAME) ServerConnectionManager manager);

        /** 绑定服务发现客户端，供 NacosAwareConnector 的注入字段解析。 */
        @BindsInstance
        Builder serviceDiscovery(ServiceDiscovery discovery);

        /** 构建编译期子图。 */
        GateConnectorComponent build();
    }

    /** 按角色专属连接管理器创建子图，供显式工厂转发。 */
    static GateConnectorComponent create(ServerConnectionManager connectionManager,
        ServiceDiscovery serviceDiscovery) {
        return DaggerGateConnectorComponent.builder()
            .connectionManager(connectionManager)
            .serviceDiscovery(serviceDiscovery)
            .build();
    }
}
