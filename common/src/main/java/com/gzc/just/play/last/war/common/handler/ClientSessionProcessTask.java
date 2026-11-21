package com.gzc.just.play.last.war.common.handler;

/** ClientSession 消息处理循环任务：替代方法引用。 */
public class ClientSessionProcessTask implements Runnable {

    private final ClientSession host;

    public ClientSessionProcessTask(ClientSession host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.processMessagesLoop();
    }
}
