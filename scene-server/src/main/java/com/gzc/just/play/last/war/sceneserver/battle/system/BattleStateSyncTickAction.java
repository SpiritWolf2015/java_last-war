package com.gzc.just.play.last.war.sceneserver.battle.system;

/**
 * BATTLE_STATE_SYNC tick 阶段任务体，以具名顶层类替代方法引用，符合 JVM 热更一文件一主体规范。
 */
public class BattleStateSyncTickAction implements Runnable {

    private final BattlePassiveTickSystem system;

    /**
     * 构造 tick 任务体。
     *
     * @param system 被动 tick 系统
     */
    public BattleStateSyncTickAction(BattlePassiveTickSystem system) {
        this.system = system;
    }

    @Override
    public void run() {
        system.processPostPassiveActionStateSync();
    }
}
