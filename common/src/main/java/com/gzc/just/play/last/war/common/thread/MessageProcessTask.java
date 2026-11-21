package com.gzc.just.play.last.war.common.thread;

/** 消息处理循环任务，替代 newThread(this::processMessages) 方法引用（JVM 热更 H2）。 */
public class MessageProcessTask implements Runnable {

    private final VirtualThreadMessageProcessor host;

    /** 构造任务。 */
    public MessageProcessTask(VirtualThreadMessageProcessor host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.processMessages();
    }
}
