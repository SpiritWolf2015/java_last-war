package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcCfg;

/** GuideBornSoldierState（自 BattleSpawnSystem 拆分出的顶层类型）。 */
public class GuideBornSoldierState {
    final GuideBornNpcCfg cfg;

    int cursor;

    long nextBornTimeMillis;

    GuideBornSoldierState(GuideBornNpcCfg cfg, long nowMillis) {
        this.cfg = cfg;
        this.cursor = 0;
        this.nextBornTimeMillis = nowMillis;
    }
}
