package com.gzc.just.play.last.war.robotclient;

/** 匹配流程异步任务：把 lambda 改写为具名 Runnable。 */
public class MatchmakingFlowTask implements Runnable {

    private final NettyRobotClient client;

    /**
     * 构造任务。
     *
     * @param client 机器人客户端
     */
    public MatchmakingFlowTask(NettyRobotClient client) {
        this.client = client;
    }

    @Override
    public void run() {
        client.runMatchmakingFlow();
    }
}
