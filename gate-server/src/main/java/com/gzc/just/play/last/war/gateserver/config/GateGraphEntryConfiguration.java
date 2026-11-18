package com.gzc.just.play.last.war.gateserver.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.gateserver.bootstrap.GateProcessGraphEntry;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;

/**
 * 网关服 图入口的显式 bean 清单（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本配置类的 {@code @Bean} 替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 构造器依赖由 {@code @Bean} 方法参数注入，字段上的 {@code @PostConstruct} / {@code @PreDestroy}
 * 仍由 Spring 对 {@code @Bean} 返回对象处理，SHALL NOT 引入双轨入口。
 */
@Configuration
public class GateGraphEntryConfiguration {

    /** 构造本服图入口。 */
    @Bean
    public GateProcessGraphEntry gateProcessGraphEntry(
            @Qualifier(GateConnectionManagerConfig.BEAN_NAME) ServerConnectionManager serverConnectionManager,
            GateServerConnector gateServerConnector, List<SimpleMessageHandler> springHandlers) {
        return new GateProcessGraphEntry(serverConnectionManager, gateServerConnector, springHandlers);
    }
}
