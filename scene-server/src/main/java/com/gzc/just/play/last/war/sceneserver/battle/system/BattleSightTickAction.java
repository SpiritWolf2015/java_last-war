package com.gzc.just.play.last.war.sceneserver.battle.system;

/**
 * BATTLE_SIGHT tick 阶段任务体，以具名顶层类替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class BattleSightTickAction implements Runnable {

    private final BattleSightTickSystem system;

    private final long nowMillis;

    /**
     * 构造 tick 任务体。
     *
     * @param system    sight tick 系统
     * @param nowMillis 当前时间（毫秒）
     */
    public BattleSightTickAction(BattleSightTickSystem system, long nowMillis) {
        this.system = system;
        this.nowMillis = nowMillis;
    }

    @Override
    public void run() {
        system.processSightTick(nowMillis);
    }
}
