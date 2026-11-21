package com.gzc.just.play.last.war.sceneserver.config;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/** GuideBornNpcCfg（自 GuideBornNpcConfigManager 拆分出的顶层类型）。 */
public record GuideBornNpcCfg(
    Position bornPos,
    Vector3 bornDir,
    int bornSpaceTimeMs,
    int bornAheadTimeMs,
    int campId,
    int closeTaskId,
    String altarIds,
    List<Integer> npcTypeIds,
    List<Position> pathPoints) {
}
