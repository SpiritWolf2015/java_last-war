package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** TargetResolver（自 Skill 拆分出的顶层类型）。 */
public interface TargetResolver {
    List<GameUnit> resolve(Skill skill);
}
