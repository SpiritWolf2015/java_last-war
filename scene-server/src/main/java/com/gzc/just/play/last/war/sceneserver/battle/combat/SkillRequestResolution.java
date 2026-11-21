package com.gzc.just.play.last.war.sceneserver.battle.combat;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** SkillRequestResolution（自 BattleCombatAppService 拆分出的顶层类型）。 */
public class SkillRequestResolution {
    final GameUnit target;

    final long targetObjGuid;

    final boolean enemyTarget;

    final boolean valid;

    SkillRequestResolution(GameUnit target, long targetObjGuid, boolean enemyTarget, boolean valid) {
        this.target = target;
        this.targetObjGuid = targetObjGuid;
        this.enemyTarget = enemyTarget;
        this.valid = valid;
    }

    GameUnit target() {
        return target;
    }

    long targetObjGuid() {
        return targetObjGuid;
    }

    boolean enemyTarget() {
        return enemyTarget;
    }

    boolean valid() {
        return valid;
    }
}
