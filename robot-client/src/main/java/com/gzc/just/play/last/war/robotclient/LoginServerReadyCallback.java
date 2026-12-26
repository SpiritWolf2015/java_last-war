package com.gzc.just.play.last.war.robotclient;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** login-server 就绪结果的具名回调：由 robot 全局 actor 发布不可变快照。 */
public class LoginServerReadyCallback implements Consumer<ServiceInstance> {

    private final RobotClientManager manager;

    /** @param manager 机器人客户端管理器 */
    public LoginServerReadyCallback(RobotClientManager manager) {
        this.manager = manager;
    }

    @Override
    public void accept(ServiceInstance instance) {
        manager.onLoginServerReady(instance);
    }
}
