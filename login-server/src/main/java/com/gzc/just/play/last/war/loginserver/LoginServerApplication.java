package com.gzc.just.play.last.war.loginserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.loginserver.handler.LoginMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.LogoutMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.PasswordResetHandler;
import com.gzc.just.play.last.war.loginserver.handler.RegisterMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.TokenValidationHandler;

/**
 * Login Server应用启动类（重构版）
 * 使用虚拟线程处理框架
 */
@SpringBootApplication(scanBasePackages = "com.gzc.just.play.last.war")
@Import({
    LoginMessageHandler.class,
    LogoutMessageHandler.class,
    RegisterMessageHandler.class,
    TokenValidationHandler.class,
    PasswordResetHandler.class,
    LoginNettyServer.class
})
public class LoginServerApplication {
    private static final Logger LOGGER = LoggerFactory.getLogger(LoginServerApplication.class);

    public static void main(String[] args) {
        LOGGER.info("Starting LoginServer Application with Virtual Thread Framework...");
        SpringApplication.run(LoginServerApplication.class, args);
        LOGGER.info("LoginServer Application started successfully with Virtual Thread Framework");
    }
}
