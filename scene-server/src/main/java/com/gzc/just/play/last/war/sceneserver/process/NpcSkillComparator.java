package com.gzc.just.play.last.war.sceneserver.process;

import java.util.Comparator;

import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/** NpcSkillComparator：NPC 技能候选排序（优先级 / CD / 施法距离 / 技能ID）。 */
public class NpcSkillComparator implements Comparator<Skill> {

    private final AiBehaviorService owner;

    public NpcSkillComparator(AiBehaviorService owner) {
        this.owner = owner;
    }

    @Override
    public int compare(Skill a, Skill b) {
        int priorityDiff = Integer.compare(
            owner.resolveNpcSkillPriority(a.getConfig()),
            owner.resolveNpcSkillPriority(b.getConfig()));
        if (priorityDiff != 0) {
            return priorityDiff;
        }
        int cooldownDiff = Integer.compare(cooldownOf(a), cooldownOf(b));
        if (cooldownDiff != 0) {
            return cooldownDiff;
        }
        int rangeDiff = Double.compare(castRangeOf(b), castRangeOf(a));
        if (rangeDiff != 0) {
            return rangeDiff;
        }
        return Integer.compare(a.getSkillId(), b.getSkillId());
    }

    private int cooldownOf(Skill s) {
        return s.getConfig() != null ? s.getConfig().getCooldownTime() : Integer.MAX_VALUE;
    }

    private double castRangeOf(Skill s) {
        SkillConfig cfg = s.getConfig();
        return cfg != null ? cfg.getCastRange() : 0d;
    }
}
