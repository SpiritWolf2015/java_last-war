package com.gzc.just.play.last.war.robotclient;

import com.gzc.just.play.last.war.robotclient.statemachine.RobotState;

/** 状态动作任务：把方法引用改写为具名 Runnable，按状态分派。 */
public class StateActionTask implements Runnable {

    private final NettyRobotClient client;

    private final RobotState state;

    /**
     * 构造任务。
     *
     * @param client 机器人客户端
     * @param state 目标状态
     */
    public StateActionTask(NettyRobotClient client, RobotState state) {
        this.client = client;
        this.state = state;
    }

    @Override
    public void run() {
        client.dispatchStateAction(state);
    }
}
