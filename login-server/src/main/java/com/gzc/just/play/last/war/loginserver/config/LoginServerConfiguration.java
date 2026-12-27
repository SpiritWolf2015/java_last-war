package com.gzc.just.play.last.war.loginserver.config;

import com.gzc.just.play.last.war.loginserver.LoginNettyServer;
import com.gzc.just.play.last.war.loginserver.bootstrap.LoginRuntimeComponent;
import com.gzc.just.play.last.war.loginserver.handler.LoginMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.LogoutMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.PasswordResetHandler;
import com.gzc.just.play.last.war.loginserver.handler.RegisterMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.TokenValidationHandler;
import com.gzc.just.play.last.war.loginserver.sdk.SDKConnector;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服启动壳的显式工厂清单：替代业务类上的构造型注解扫描（8.2d-2-1 试点）。
 *
 * <p>8 个业务类由本类显式构造；字段依赖与配置值由 {@code LoginRuntimeBootstrap}
 * 经各类的 {@code configure} 方法显式注入，生命周期由启动壳显式 init/close 调用，
 * SHALL NOT 依赖容器回调。构造器化收敛留后续子批。
 */
public class LoginServerConfiguration {

    private final LoginRuntimeComponent component = LoginRuntimeComponent.create();

    public LoginNettyServer loginNettyServer() {
        return new LoginNettyServer();
    }

    public LoginMessageHandler loginMessageHandler() {
        return new LoginMessageHandler();
    }

    public LogoutMessageHandler logoutMessageHandler() {
        return new LogoutMessageHandler();
    }

    public PasswordResetHandler passwordResetHandler() {
        return new PasswordResetHandler();
    }

    public RegisterMessageHandler registerMessageHandler() {
        return new RegisterMessageHandler();
    }

    public TokenValidationHandler tokenValidationHandler() {
        return new TokenValidationHandler();
    }

    public SDKConnector sdkConnector() {
        return new SDKConnector();
    }

    public AuthService authService() {
        return component.authService();
    }
}
