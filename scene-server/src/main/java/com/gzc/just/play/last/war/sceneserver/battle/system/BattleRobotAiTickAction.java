package com.gzc.just.play.last.war.sceneserver.battle.system;

/**
 * BATTLE_AI tick 阶段任务体，以具名顶层类替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class BattleRobotAiTickAction implements Runnable {

    private final BattleRobotAiTickSystem system;

    private final long nowMillis;

    /**
     * 构造 tick 任务体。
     *
     * @param system    AI tick 系统
     * @param nowMillis 当前时间（毫秒）
     */
    public BattleRobotAiTickAction(BattleRobotAiTickSystem system, long nowMillis) {
        this.system = system;
        this.nowMillis = nowMillis;
    }

    @Override
    public void run() {
        system.processRobotAiTick(nowMillis);
    }
}
