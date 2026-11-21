package com.gzc.just.play.last.war.sceneserver.config;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/** CommonWildMonsterSpawnCfg（自 CommonWildMonsterConfigManager 拆分出的顶层类型）。 */
public record CommonWildMonsterSpawnCfg(
    int pointId,
    int level,
    List<Integer> npcTypeIds,
    int num,
    boolean random,
    Position bornPos,
    Vector3 bornDir,
    long refreshTimeMillis) {
}
