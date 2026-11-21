package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.HashSet;
import java.util.Set;

/** WildMonsterBornInfo（自 BattleSpawnSystem 拆分出的顶层类型）。 */
public class WildMonsterBornInfo {
    long nextBornTimeCfgMillis;

    long nextBornTimeMillis;

    final Set<Integer> aliveMonsterTypeIds = new HashSet<>();
}
