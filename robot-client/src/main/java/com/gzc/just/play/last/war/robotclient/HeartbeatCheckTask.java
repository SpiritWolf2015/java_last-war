package com.gzc.just.play.last.war.robotclient;

/** 心跳巡检定时任务：把 scheduleAtFixedRate 的方法引用改写为具名 Runnable。 */
public class HeartbeatCheckTask implements Runnable {

    private final RobotClientManager manager;

    /**
     * 构造任务。
     *
     * @param manager 机器人客户端管理器
     */
    public HeartbeatCheckTask(RobotClientManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        manager.checkHeartbeats();
    }
}
