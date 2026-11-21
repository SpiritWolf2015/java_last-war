package com.gzc.just.play.last.war.sceneserver.battle.system;

/**
 * BATTLE_PASSIVE tick 阶段任务体，以具名顶层类替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class BattlePassiveTickAction implements Runnable {

    private final BattlePassiveTickSystem system;

    private final long nowMillis;

    private final int deltaMillis;

    /**
     * 构造 tick 任务体。
     *
     * @param system      被动 tick 系统
     * @param nowMillis   当前时间（毫秒）
     * @param deltaMillis 帧间隔（毫秒）
     */
    public BattlePassiveTickAction(BattlePassiveTickSystem system, long nowMillis, int deltaMillis) {
        this.system = system;
        this.nowMillis = nowMillis;
        this.deltaMillis = deltaMillis;
    }

    @Override
    public void run() {
        system.processPassiveSkillTick(nowMillis, deltaMillis);
    }
}
