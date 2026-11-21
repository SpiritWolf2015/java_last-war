package com.gzc.just.play.last.war.centralserver.bootstrap;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;

/** 战斗清理定时任务，替代 registerPeriodicTask 的方法引用（JVM 热更 H2）。 */
public class BattleCleanupTask implements Runnable {

    private final BattleManager battleManager;

    /** 构造任务。 */
    public BattleCleanupTask(BattleManager battleManager) {
        this.battleManager = battleManager;
    }

    @Override
    public void run() {
        battleManager.cleanupExpiredBattles();
    }
}
