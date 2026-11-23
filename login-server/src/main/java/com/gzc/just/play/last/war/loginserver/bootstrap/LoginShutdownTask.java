package com.gzc.just.play.last.war.loginserver.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 登录服关闭钩子任务：具名顶层类替代 lambda，关闭时逆序执行显式生命周期回调。
 */
public class LoginShutdownTask implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoginShutdownTask.class);

    private final LoginRuntimeBootstrap bootstrap;

    /**
     * 构造关闭钩子任务。
     *
     * @param bootstrap 登录服显式装配入口
     */
    public LoginShutdownTask(LoginRuntimeBootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    @Override
    public void run() {
        LOGGER.info("LoginServer shutdown hook triggered");
        bootstrap.close();
    }
}
