package com.gzc.just.play.last.war.sceneserver.battle.system;

/** AltarBornTickAction：battle tick 阶段回调。 */
public class AltarBornTickAction implements Runnable {

    private final BattleSpawnSystem owner;

    private final long nowMillis;

    public AltarBornTickAction(BattleSpawnSystem owner, long nowMillis) {
        this.owner = owner;
        this.nowMillis = nowMillis;
    }

    @Override
    public void run() {
        owner.processAltarBornSoldier(nowMillis);
    }
}
