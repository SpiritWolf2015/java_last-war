package com.gzc.just.play.last.war.centralserver.service;

import java.util.function.Consumer;

/**
 * 连接状态 owner 线程的结果回投命令体：把不可变结果值交给业务 actor 上的具名动作。
 *
 * @param <T> 结果值类型
 */
public class CentralValueBackCommand<T> implements Runnable {

    private final Consumer<T> action;

    private final T value;

    /**
     * @param action 在 central 全局 actor 内执行的具名动作
     * @param value 不可变结果值
     */
    public CentralValueBackCommand(Consumer<T> action, T value) {
        this.action = action;
        this.value = value;
    }

    @Override
    public void run() {
        action.accept(value);
    }
}
