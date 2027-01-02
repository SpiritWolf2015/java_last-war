package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** TargetWithDist（自 UnitSkillManagerAccess 拆分出的顶层类型）。 */
public class TargetWithDist {
    final GameUnit unit;

    final double dist2;

    TargetWithDist(GameUnit unit, double dist2) {
        this.unit = unit;
        this.dist2 = dist2;
    }
}
