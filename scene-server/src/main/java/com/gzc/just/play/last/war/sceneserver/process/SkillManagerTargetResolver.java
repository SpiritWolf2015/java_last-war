package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.TargetResolver;

/** 由 SkillManager 提供的目标解析器，委托其运行态单位扫描。 */
public class SkillManagerTargetResolver implements TargetResolver {

    /** 承载目标扫描逻辑的技能管理器。 */
    private final SkillManager owner;

    public SkillManagerTargetResolver(SkillManager owner) {
        this.owner = owner;
    }

    @Override
    public java.util.List<GameUnit> resolve(Skill skill) {
        return owner.resolveTargetsForSkill(skill);
    }
}
