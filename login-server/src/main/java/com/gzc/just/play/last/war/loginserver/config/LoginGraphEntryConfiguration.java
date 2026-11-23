package com.gzc.just.play.last.war.loginserver.config;

import java.util.List;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.loginserver.bootstrap.LoginProcessGraphEntry;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服图入口的显式工厂（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本类的显式工厂方法替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 构造参数由 {@code LoginRuntimeBootstrap} 显式传入，图入口的初始化与关闭由启动壳显式调用，
 * SHALL NOT 引入第二装配入口。
 */
public class LoginGraphEntryConfiguration {

    /** 构造本服图入口。 */
    public LoginProcessGraphEntry loginProcessGraphEntry(
            SDKConfig sdkConfig, ServiceDiscovery serviceDiscovery, AuthService authService,
            List<SimpleMessageHandler> springHandlers) {
        return new LoginProcessGraphEntry(sdkConfig, serviceDiscovery, authService, springHandlers);
    }
}
