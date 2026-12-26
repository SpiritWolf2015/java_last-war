package com.gzc.just.play.last.war.robotclient;

/** 匹配流程 tick 任务：按 300ms 分步推进，SHALL NOT 保留 Thread.sleep 循环。 */
public class MatchmakingFlowTickTask implements Runnable {

    private final NettyRobotClient client;

    private int step;

    private long nextStepAt;

    private boolean done;

    /** @param client 机器人客户端宿主 */
    public MatchmakingFlowTickTask(NettyRobotClient client) {
        this.client = client;
        this.step = 0;
        this.nextStepAt = 0L;
        this.done = false;
    }

    @Override
    public void run() {
        if (done || System.currentTimeMillis() < nextStepAt) {
            return;
        }
        if (step == 0) {
            client.matchmakingStepZeroInOwnerThread();
            step = 1;
        } else if (step == 1) {
            client.matchmakingStepOneInOwnerThread();
            step = 2;
        } else {
            client.matchmakingStepTwoInOwnerThread();
            done = true;
            return;
        }
        nextStepAt = System.currentTimeMillis() + 300L;
    }
}
