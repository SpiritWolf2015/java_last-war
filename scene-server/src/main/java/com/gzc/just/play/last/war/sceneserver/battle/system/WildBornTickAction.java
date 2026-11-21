package com.gzc.just.play.last.war.sceneserver.battle.system;

/** WildBornTickAction：battle tick 阶段回调。 */
public class WildBornTickAction implements Runnable {

    private final BattleSpawnSystem owner;

    private final long nowMillis;

    public WildBornTickAction(BattleSpawnSystem owner, long nowMillis) {
        this.owner = owner;
        this.nowMillis = nowMillis;
    }

    @Override
    public void run() {
        owner.processCommonWildMonsterBorn(nowMillis);
    }
}
