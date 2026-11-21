package com.gzc.just.play.last.war.common.handler;

/** ServerSession 消息处理循环任务：替代方法引用。 */
public class ServerSessionProcessTask implements Runnable {

    private final ServerSession host;

    public ServerSessionProcessTask(ServerSession host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.processMessagesLoop();
    }
}
