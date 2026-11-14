package com.gzc.just.play.last.war.gateserver.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.gateserver.handler.AskPingSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.CentralMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCFromSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCHandler;
import com.gzc.just.play.last.war.gateserver.handler.SceneMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.SimpleLoginHandler;

/**
 * 网关服启动壳的显式 bean 清单：替代业务类上的构造型注解扫描（8.2d-2-2 试点）。
 *
 * <p>8 个业务类的 {@code @Component} 已清除，改由本配置类显式构造；字段上的
 * {@code @Autowired} / {@code @Value} / {@code @PostConstruct} 仍由 Spring 对
 * {@code @Bean} 返回对象处理，构造器注入收敛留后续子批，SHALL NOT 引入双轨入口。
 */
@Configuration
public class GateServerConfiguration {

    /** 构造网关服 Netty 服务器，bean 名沿用历史显式名。 */
    @Bean("gateNettyServer")
    public GateNettyServer gateNettyServer() {
        return new GateNettyServer();
    }

    /** 构造 GateServer 连接组件。 */
    @Bean
    public GateServerConnector gateServerConnector(
        @Qualifier(GateConnectionManagerConfig.BEAN_NAME) ServerConnectionManager connectionManager) {
        return new GateServerConnector(connectionManager);
    }

    /** 构造 AskPingSS 处理器。 */
    @Bean
    public AskPingSSHandler askPingSSHandler() {
        return new AskPingSSHandler();
    }

    /** 构造中央服消息转发器。 */
    @Bean
    public CentralMessageForwarder centralMessageForwarder(GateServerConnector gateServerConnector) {
        return new CentralMessageForwarder(gateServerConnector);
    }

    /** 构造 OrderPostToGCFromSS 处理器。 */
    @Bean
    public OrderPostToGCFromSSHandler orderPostToGCFromSSHandler() {
        return new OrderPostToGCFromSSHandler();
    }

    /** 构造 OrderPostToGC 处理器。 */
    @Bean
    public OrderPostToGCHandler orderPostToGCHandler() {
        return new OrderPostToGCHandler();
    }

    /** 构造场景服消息转发器。 */
    @Bean
    public SceneMessageForwarder sceneMessageForwarder(GateServerConnector gateServerConnector) {
        return new SceneMessageForwarder(gateServerConnector);
    }

    /** 构造 SimpleLogin 处理器。 */
    @Bean
    public SimpleLoginHandler simpleLoginHandler(GateServerConnector gateServerConnector,
        GateTokenService gateTokenService) {
        return new SimpleLoginHandler(gateServerConnector, gateTokenService);
    }
}
