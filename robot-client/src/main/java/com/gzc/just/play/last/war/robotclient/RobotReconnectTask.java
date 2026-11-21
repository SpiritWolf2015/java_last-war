package com.gzc.just.play.last.war.robotclient;

import java.util.concurrent.atomic.AtomicBoolean;

/** 机器人重连异步任务：把 submit 的 lambda 改写为具名 Runnable。 */
public class RobotReconnectTask implements Runnable {

    private final RobotClientManager manager;

    private final long robotId;

    private final RobotClient robot;

    private final AtomicBoolean inProgress;

    /**
     * 构造任务。
     *
     * @param manager 机器人客户端管理器
     * @param robotId 机器人编号
     * @param robot 机器人客户端
     * @param inProgress 重连进行标记
     */
    public RobotReconnectTask(RobotClientManager manager, long robotId, RobotClient robot,
        AtomicBoolean inProgress) {
        this.manager = manager;
        this.robotId = robotId;
        this.robot = robot;
        this.inProgress = inProgress;
    }

    @Override
    public void run() {
        manager.runReconnect(robotId, robot, inProgress);
    }
}
