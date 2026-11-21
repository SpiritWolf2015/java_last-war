package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/** Snapshot（自 SkillStateSyncSystem 拆分出的顶层类型）。 */
public final class Snapshot {
    final SkillState state;

    final int skillId;

    final long tarGuid;

    Snapshot(SkillState state, int skillId, long tarGuid) {
        this.state = state;
        this.skillId = skillId;
        this.tarGuid = tarGuid;
    }

    boolean sameAs(Snapshot other) {
        if (other == null) {
            return false;
        }
        return this.state == other.state && this.skillId == other.skillId && this.tarGuid == other.tarGuid;
    }
}
