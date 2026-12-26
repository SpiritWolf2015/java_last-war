package com.gzc.just.play.last.war.robotclient;

import java.util.function.LongConsumer;

/** 机器人会话 ID 发布的具名回调：命令通道 owner 线程内回调机器人客户端。 */
public class RobotSessionCallback implements LongConsumer {

    private final NettyRobotClient client;

    /**
     * @param client 机器人客户端宿主
     */
    public RobotSessionCallback(NettyRobotClient client) {
        this.client = client;
    }

    @Override
    public void accept(long sessionId) {
        client.onSessionStarted(sessionId);
    }
}
