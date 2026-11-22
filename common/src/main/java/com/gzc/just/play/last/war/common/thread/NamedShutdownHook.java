package com.gzc.just.play.last.war.common.thread;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 服务器进程关闭钩子任务（具名顶层类，替代 lambda，满足 JVM 热更一文件一主体约束）。
 *
 * <p>由各服务器手写 {@code main()} 注册到 {@code Runtime#addShutdownHook}，关闭时打印归因日志；
 * 生命周期清理逻辑由各服务器后续按需扩展。
 */
public class NamedShutdownHook implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(NamedShutdownHook.class);

    /** 服务器名称，用于关闭日志归因。 */
    private final String serverName;

    /**
     * 构造关闭钩子任务。
     *
     * @param serverName 服务器名称
     */
    public NamedShutdownHook(String serverName) {
        this.serverName = serverName;
    }

    @Override
    public void run() {
        LOGGER.info("{} shutdown hook triggered", serverName);
    }
}
