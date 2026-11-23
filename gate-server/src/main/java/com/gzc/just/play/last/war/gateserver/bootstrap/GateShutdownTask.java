package com.gzc.just.play.last.war.gateserver.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 网关服关闭钩子任务：具名顶层类替代 lambda，关闭时逆序执行显式生命周期回调。
 */
public class GateShutdownTask implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(GateShutdownTask.class);

    private final GateRuntimeBootstrap bootstrap;

    /**
     * 构造关闭钩子任务。
     *
     * @param bootstrap 网关服显式装配入口
     */
    public GateShutdownTask(GateRuntimeBootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    @Override
    public void run() {
        LOGGER.info("GateServer shutdown hook triggered");
        bootstrap.close();
    }
}
