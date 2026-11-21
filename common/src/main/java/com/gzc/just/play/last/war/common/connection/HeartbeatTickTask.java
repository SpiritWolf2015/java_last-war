package com.gzc.just.play.last.war.common.connection;

/** 周期心跳巡检任务。 */
public class HeartbeatTickTask implements Runnable {
    private final ServerConnectionManager host;

    public HeartbeatTickTask(ServerConnectionManager host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.heartbeatTick();
    }
}
