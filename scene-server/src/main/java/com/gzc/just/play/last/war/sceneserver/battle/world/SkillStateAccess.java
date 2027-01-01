package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 技能状态判定的只读窄接口：由 SkillStateService 承接，
 * 供 dao 层持有，避免直接引用战斗内 service 实现类型。
 */
public interface SkillStateAccess {

    boolean isRunning(SkillState state);

    boolean canBeInterrupted(SkillState state);
}
