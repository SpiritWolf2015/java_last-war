package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcCfg;

/** AltarBornSoldierState（自 BattleSpawnSystem 拆分出的顶层类型）。 */
public class AltarBornSoldierState {
    final int altarId;

    final AltarBornNpcCfg cfg;

    int monsterTypeId;

    int campId;

    long nextBornTimeMillis;

    int aliveBornNum;

    AltarBornSoldierState(int altarId,
        AltarBornNpcCfg cfg,
        int monsterTypeId,
        int campId,
        long nextBornTimeMillis) {
        this.altarId = altarId;
        this.cfg = cfg;
        this.monsterTypeId = monsterTypeId;
        this.campId = campId;
        this.nextBornTimeMillis = nextBornTimeMillis;
        this.aliveBornNum = 0;
    }
}
