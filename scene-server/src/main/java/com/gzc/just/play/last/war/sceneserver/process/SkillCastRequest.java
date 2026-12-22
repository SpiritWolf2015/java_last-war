package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** SkillCastRequest（自 AiBehaviorService 拆分出的顶层类型）。 */
public class SkillCastRequest {
    final GameUnit target;

    final float x;

    final float y;

    final float z;

    SkillCastRequest(GameUnit target, float x, float y, float z) {
        this.target = target;
        this.x = x;
        this.y = y;
        this.z = z;
    }
}
