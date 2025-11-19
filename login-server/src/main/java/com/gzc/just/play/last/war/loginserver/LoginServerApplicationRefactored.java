package com.gzc.just.play.last.war.loginserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import com.gzc.just.play.last.war.loginserver.handler.*;

/**
 * Login Server应用启动类（重构版）
 * 使用虚拟线程处理框架
 */
@SpringBootApplication
@Import({
    LoginMessageHandler.class,
    LogoutMessageHandler.class,
    RegisterMessageHandler.class,
    TokenValidationHandler.class,
    PasswordResetHandler.class,
    LoginNettyServer.class
})
public class LoginServerApplicationRefactored {
    private static final Logger log = LoggerFactory.getLogger(LoginServerApplicationRefactored.class);

    public static void main(String[] args) {
        log.info("Starting LoginServer Application with Virtual Thread Framework...");
        SpringApplication.run(LoginServerApplicationRefactored.class, args);
        log.info("LoginServer Application started successfully with Virtual Thread Framework");
    }
}