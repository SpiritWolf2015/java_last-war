package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/** CommonWildMonsterSpawnPoint（自 BattleSpawnSystem 拆分出的顶层类型）。 */
public final class CommonWildMonsterSpawnPoint {
    final int pointId;

    final int level;

    final List<Integer> npcTypeIds;

    final int num;

    final boolean random;

    final Position bornPos;

    final Vector3 bornDir;

    final long refreshTimeMillis;

    CommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds, int num, boolean random,
        Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
        this.pointId = pointId;
        this.level = level;
        this.npcTypeIds = npcTypeIds;
        this.num = num;
        this.random = random;
        this.bornPos = bornPos;
        this.bornDir = bornDir;
        this.refreshTimeMillis = refreshTimeMillis;
    }
}
