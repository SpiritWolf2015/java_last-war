package com.gzc.just.play.last.war.sceneserver.battle.system;

/** SolderBornTickAction：battle tick 阶段回调。 */
public class SolderBornTickAction implements Runnable {

    private final BattleSpawnSystem owner;

    private final long nowMillis;

    public SolderBornTickAction(BattleSpawnSystem owner, long nowMillis) {
        this.owner = owner;
        this.nowMillis = nowMillis;
    }

    @Override
    public void run() {
        owner.processSolderBorn(nowMillis);
    }
}
