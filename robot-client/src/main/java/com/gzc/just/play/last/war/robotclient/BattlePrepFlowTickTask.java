package com.gzc.just.play.last.war.robotclient;

/** 战斗准备流程 tick 任务：按 50ms 判定 EnterBattle 回包与子状态，SHALL NOT 保留 Thread.sleep 轮询。 */
public class BattlePrepFlowTickTask implements Runnable {

    private final NettyRobotClient client;

    private int step;

    private long deadline;

    private boolean done;

    /** @param client 机器人客户端宿主 */
    public BattlePrepFlowTickTask(NettyRobotClient client) {
        this.client = client;
        this.step = 0;
        this.deadline = 0L;
        this.done = false;
    }

    @Override
    public void run() {
        if (done) {
            return;
        }
        if (step == 0) {
            client.battlePrepStartInOwnerThread();
            step = 1;
            deadline = System.currentTimeMillis() + 5000L;
            return;
        }
        if (client.battlePrepAckedInOwnerThread()) {
            step = 5;
            deadline = System.currentTimeMillis() + 3000L;
            return;
        }
        if (System.currentTimeMillis() < deadline) {
            return;
        }
        if (step == 1) {
            client.battlePrepRetryInOwnerThread();
            step = 2;
            deadline = System.currentTimeMillis() + 3000L;
        } else if (step == 2) {
            if (client.battlePrepAckedInOwnerThread()) {
                step = 5;
                deadline = System.currentTimeMillis() + 3000L;
            } else {
                done = true;
                client.battlePrepGiveUpInOwnerThread();
            }
        } else if (step == 5) {
            if (client.battlePrepTrySelectReadyInOwnerThread()) {
                client.battlePrepSelectHeroInOwnerThread();
                done = true;
            } else if (System.currentTimeMillis() >= deadline) {
                done = true;
                client.battlePrepSelectTimeoutInOwnerThread();
            }
        }
    }
}
