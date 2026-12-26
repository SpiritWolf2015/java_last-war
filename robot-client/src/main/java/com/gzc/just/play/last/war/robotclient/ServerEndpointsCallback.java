package com.gzc.just.play.last.war.robotclient;

import java.util.function.Consumer;

/** 服务器地址快照的具名回调：由 robot 全局 actor 发布不可变快照。 */
public class ServerEndpointsCallback implements Consumer<ServerEndpointSnapshot> {

    private final RobotClientManager manager;

    /** @param manager 机器人客户端管理器 */
    public ServerEndpointsCallback(RobotClientManager manager) {
        this.manager = manager;
    }

    @Override
    public void accept(ServerEndpointSnapshot snapshot) {
        manager.applyServerAddresses(snapshot);
    }
}
