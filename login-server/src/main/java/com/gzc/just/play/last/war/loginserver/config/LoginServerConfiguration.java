package com.gzc.just.play.last.war.loginserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.loginserver.LoginNettyServer;
import com.gzc.just.play.last.war.loginserver.handler.LoginMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.LogoutMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.PasswordResetHandler;
import com.gzc.just.play.last.war.loginserver.handler.RegisterMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.TokenValidationHandler;
import com.gzc.just.play.last.war.loginserver.sdk.SDKConnector;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服启动壳的显式 bean 清单：替代业务类上的构造型注解扫描（8.2d-2-1 试点）。
 *
 * <p>8 个业务类的 @Component / @Service 已清除，改由本配置类显式构造；
 * 字段上的 @Autowired / @Value / @PostConstruct 仍由 Spring 对 @Bean 返回对象处理，
 * 构造器注入收敛留后续子批，SHALL NOT 在本批引入双轨入口。
 */
@Configuration
public class LoginServerConfiguration {

    @Bean("loginNettyServer")
    public LoginNettyServer loginNettyServer() {
        return new LoginNettyServer();
    }

    @Bean
    public LoginMessageHandler loginMessageHandler() {
        return new LoginMessageHandler();
    }

    @Bean
    public LogoutMessageHandler logoutMessageHandler() {
        return new LogoutMessageHandler();
    }

    @Bean
    public PasswordResetHandler passwordResetHandler() {
        return new PasswordResetHandler();
    }

    @Bean
    public RegisterMessageHandler registerMessageHandler() {
        return new RegisterMessageHandler();
    }

    @Bean
    public TokenValidationHandler tokenValidationHandler() {
        return new TokenValidationHandler();
    }

    @Bean
    public SDKConnector sdkConnector() {
        return new SDKConnector();
    }

    @Bean
    public AuthService authService() {
        return new AuthService();
    }
}
