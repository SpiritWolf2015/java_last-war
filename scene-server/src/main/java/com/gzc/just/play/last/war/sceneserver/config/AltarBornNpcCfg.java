package com.gzc.just.play.last.war.sceneserver.config;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.model.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

/** AltarBornNpcCfg（自 AltarBornNpcConfigManager 拆分出的顶层类型）。 */
public record AltarBornNpcCfg(
    int altarId,
    int pathId,
    long bornSpaceTimeMillis,
    int bornNum,
    int maxBornNum,
    Position bornPos,
    Vector3 bornDir,
    List<Position> pathPoints) {
}
