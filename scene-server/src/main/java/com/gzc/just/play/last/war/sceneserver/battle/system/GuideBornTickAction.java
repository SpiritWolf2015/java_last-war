package com.gzc.just.play.last.war.sceneserver.battle.system;

/** GuideBornTickAction：battle tick 阶段回调。 */
public class GuideBornTickAction implements Runnable {

    private final BattleSpawnSystem owner;

    private final long nowMillis;

    public GuideBornTickAction(BattleSpawnSystem owner, long nowMillis) {
        this.owner = owner;
        this.nowMillis = nowMillis;
    }

    @Override
    public void run() {
        owner.processGuideBornSoldier(nowMillis);
    }
}
