package com.gzc.just.play.last.war.common.thread;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** 消息处理器虚拟线程工厂，替代 threadFactory 的 lambda（JVM 热更 H2）。 */
public class ProcessorThreadFactory implements ThreadFactory {

    private final String processorName;

    private final AtomicInteger threadCounter;

    /** 构造工厂。 */
    public ProcessorThreadFactory(String processorName, AtomicInteger threadCounter) {
        this.processorName = processorName;
        this.threadCounter = threadCounter;
    }

    @Override
    public Thread newThread(Runnable r) {
        Thread thread = Thread.ofVirtual().unstarted(r);
        thread.setName(processorName + "-VirtualThread-" + threadCounter.incrementAndGet());
        thread.setDaemon(true);
        return thread;
    }
}
