package com.gzc.just.play.last.war.centralserver.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 中心服关闭钩子任务：具名顶层类替代 lambda，关闭时逆序执行显式生命周期回调。
 */
public class CentralShutdownTask implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralShutdownTask.class);

    private final CentralRuntimeBootstrap bootstrap;

    /**
     * 构造关闭钩子任务。
     *
     * @param bootstrap 中心服显式装配入口
     */
    public CentralShutdownTask(CentralRuntimeBootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    @Override
    public void run() {
        LOGGER.info("CentralServer shutdown hook triggered");
        bootstrap.close();
    }
}
