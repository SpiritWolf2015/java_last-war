package com.gzc.just.play.last.war.balanceserver.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 平衡服关闭钩子任务：具名顶层类替代 lambda，关闭时逆序执行显式生命周期回调。
 */
public class BalanceShutdownTask implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceShutdownTask.class);

    private final BalanceRuntimeBootstrap bootstrap;

    /**
     * 构造关闭钩子任务。
     *
     * @param bootstrap 平衡服显式装配入口
     */
    public BalanceShutdownTask(BalanceRuntimeBootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    @Override
    public void run() {
        LOGGER.info("BalanceServer shutdown hook triggered");
        bootstrap.close();
    }
}
