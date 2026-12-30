package com.gzc.just.play.last.war.gateserver.config;

import javax.inject.Named;

import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.gateserver.handler.AskPingSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.CentralMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCFromSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCHandler;
import com.gzc.just.play.last.war.gateserver.handler.SceneMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.SimpleLoginHandler;

/**
 * 网关服启动壳的显式工厂清单：替代业务类上的构造型注解扫描（8.2d-2-2 试点）。
 *
 * <p>8 个业务类由本类显式构造；字段依赖与配置值由 {@code GateRuntimeBootstrap}
 * 经各类的 {@code configure} 方法显式注入，生命周期由启动壳显式 init/close 调用，
 * SHALL NOT 依赖容器回调。构造器化收敛留后续子批。
 */
public class GateServerConfiguration {

    /** 构造网关服 Netty 服务器，bean 名沿用历史显式名。 */
    public GateNettyServer gateNettyServer() {
        return new GateNettyServer();
    }

    /** 构造 GateServer 连接组件。 */
    public GateServerConnector gateServerConnector(
        @Named(GateConnectionManagerConfig.BEAN_NAME) ServerConnectionManager connectionManager,
        ServiceDiscovery serviceDiscovery) {
        return GateConnectorComponent.create(connectionManager, serviceDiscovery).gateServerConnector();
    }

    /** 构造 AskPingSS 处理器。 */
    public AskPingSSHandler askPingSSHandler() {
        return new AskPingSSHandler();
    }

    /** 构造中央服消息转发器。 */
    public CentralMessageForwarder centralMessageForwarder(GateServerConnector gateServerConnector) {
        return new CentralMessageForwarder(gateServerConnector);
    }

    /** 构造 OrderPostToGCFromSS 处理器。 */
    public OrderPostToGCFromSSHandler orderPostToGCFromSSHandler() {
        return new OrderPostToGCFromSSHandler();
    }

    /** 构造 OrderPostToGC 处理器。 */
    public OrderPostToGCHandler orderPostToGCHandler() {
        return new OrderPostToGCHandler();
    }

    /** 构造场景服消息转发器。 */
    public SceneMessageForwarder sceneMessageForwarder(GateServerConnector gateServerConnector) {
        return new SceneMessageForwarder(gateServerConnector);
    }

    /** 构造 SimpleLogin 处理器。 */
    public SimpleLoginHandler simpleLoginHandler(GateServerConnector gateServerConnector,
        GateTokenService gateTokenService) {
        return new SimpleLoginHandler(gateServerConnector, gateTokenService);
    }
}
