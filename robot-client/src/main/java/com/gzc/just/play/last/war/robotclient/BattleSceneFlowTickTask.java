package com.gzc.just.play.last.war.robotclient;

/** 战斗场景流程 tick 任务：按 500ms 分步推进，SHALL NOT 保留 Thread.sleep 循环。 */
public class BattleSceneFlowTickTask implements Runnable {

    private final NettyRobotClient client;

    private int step;

    private long nextStepAt;

    private boolean done;

    /** @param client 机器人客户端宿主 */
    public BattleSceneFlowTickTask(NettyRobotClient client) {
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
            client.battleSceneStepZeroInOwnerThread();
            step = 1;
            nextStepAt = System.currentTimeMillis() + 500L;
        } else {
            client.battleSceneStepOneInOwnerThread();
            done = true;
        }
    }
}
