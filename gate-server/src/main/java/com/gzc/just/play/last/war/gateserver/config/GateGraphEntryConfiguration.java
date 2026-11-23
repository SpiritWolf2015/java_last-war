package com.gzc.just.play.last.war.gateserver.config;

import java.util.List;
import javax.inject.Named;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.gateserver.bootstrap.GateProcessGraphEntry;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;

/**
 * 网关服图入口的显式工厂（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本类的显式工厂方法替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 构造参数由 {@code GateRuntimeBootstrap} 显式传入，图入口的初始化与关闭由启动壳显式调用，
 * SHALL NOT 引入第二装配入口。
 */
public class GateGraphEntryConfiguration {

    /** 构造本服图入口。 */
    public GateProcessGraphEntry gateProcessGraphEntry(
            @Named(GateConnectionManagerConfig.BEAN_NAME) ServerConnectionManager serverConnectionManager,
            GateServerConnector gateServerConnector, List<SimpleMessageHandler> springHandlers) {
        return new GateProcessGraphEntry(serverConnectionManager, gateServerConnector, springHandlers);
    }
}
