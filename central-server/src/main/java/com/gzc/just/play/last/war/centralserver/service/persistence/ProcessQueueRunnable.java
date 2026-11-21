package com.gzc.just.play.last.war.centralserver.service.persistence;

/** 队列消费任务，替代 executorService.submit(this::processQueue) 方法引用（JVM 热更 H2）。 */
public class ProcessQueueRunnable implements Runnable {

    private final AsyncPersistenceManager manager;

    /** 构造任务。 */
    public ProcessQueueRunnable(AsyncPersistenceManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        manager.processQueue();
    }
}
