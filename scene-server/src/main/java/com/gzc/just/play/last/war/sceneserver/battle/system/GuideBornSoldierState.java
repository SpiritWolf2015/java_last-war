package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;

/** GuideBornSoldierState（自 BattleSpawnSystem 拆分出的顶层类型）。 */
public class GuideBornSoldierState {
    final GuideBornNpcConfigManager.GuideBornNpcCfg cfg;

    int cursor;

    long nextBornTimeMillis;

    GuideBornSoldierState(GuideBornNpcConfigManager.GuideBornNpcCfg cfg, long nowMillis) {
        this.cfg = cfg;
        this.cursor = 0;
        this.nextBornTimeMillis = nowMillis;
    }
}
