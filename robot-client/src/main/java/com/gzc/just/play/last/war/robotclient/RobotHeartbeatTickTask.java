package com.gzc.just.play.last.war.robotclient;

/** 心跳 tick 任务：按 5000ms 周期在 owner 线程内发送，SHALL NOT 保留 Thread.sleep 循环。 */
public class RobotHeartbeatTickTask implements Runnable {

    private final NettyRobotClient client;

    /** @param client 机器人客户端宿主 */
    public RobotHeartbeatTickTask(NettyRobotClient client) {
        this.client = client;
    }

    @Override
    public void run() {
        client.heartbeatTickInOwnerThread();
    }
}
