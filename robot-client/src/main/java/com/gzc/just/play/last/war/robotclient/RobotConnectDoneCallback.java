package com.gzc.just.play.last.war.robotclient;

import java.util.function.Consumer;

/** 机器人连接结果的具名回调：由 robot 全局 actor 发布结果后回写管理器状态。 */
public class RobotConnectDoneCallback implements Consumer<Boolean> {

    private final RobotClientManager manager;

    private final RobotClient robot;

    private final RobotClientConfig runtimeConfig;

    private final boolean reconnect;

    /**
     * @param manager 机器人客户端管理器
     * @param robot 机器人客户端
     * @param runtimeConfig 运行期配置
     * @param reconnect 是否为重连
     */
    public RobotConnectDoneCallback(RobotClientManager manager, RobotClient robot,
        RobotClientConfig runtimeConfig, boolean reconnect) {
        this.manager = manager;
        this.robot = robot;
        this.runtimeConfig = runtimeConfig;
        this.reconnect = reconnect;
    }

    @Override
    public void accept(Boolean ok) {
        manager.onRobotConnectDone(robot, runtimeConfig, reconnect, Boolean.TRUE.equals(ok));
    }
}
