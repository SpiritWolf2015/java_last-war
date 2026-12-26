package com.gzc.just.play.last.war.robotclient;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 机器人客户端状态的具名命令：所有跨线程入口只投递本命令，命令体在
 * {@code vt-robot-global-actor-} owner 线程内按 action 分派执行。
 *
 * <p>args 按 action 约定取用，SHALL NOT 用 lambda / 方法引用 / 匿名类表达动作。
 */
public class RobotClientCommand implements ProcessGlobalCommand {

    private final NettyRobotClient client;

    private final int action;

    private final Object[] args;

    /**
     * @param client 机器人客户端宿主
     * @param action 动作编号
     * @param args 动作参数
     */
    public RobotClientCommand(NettyRobotClient client, int action, Object... args) {
        this.client = client;
        this.action = action;
        this.args = args;
    }

    @Override
    public void execute() {
        client.executeInOwnerThread(action, args);
    }
}
