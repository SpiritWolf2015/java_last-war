package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.Comparator;

import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;

/**
 * 对齐 C++ PrepareSkill 的候选技能弱排序：按目标语义、CD、施法距离、skillId 四级比较。
 * <p>
 * 原本用 {@code Comparator.comparingInt(...).thenComparingXxx(...)} 链式 lambda / 方法引用表达，
 * 为满足 JVM 热更「禁止 lambda 与方法引用」约束，改为具名顶层 {@link Comparator} 实现，
 * 排序上下文（锁定目标语义）由构造器注入。
 */
public class SkillCandidateComparator implements Comparator<SkillConfig> {

    /** 是否存在有效的锁定目标。 */
    private final boolean hasTarget;

    /** 锁定目标是否为自身。 */
    private final boolean targetIsSelf;

    /** 锁定目标是否为敌方。 */
    private final boolean targetIsEnemy;

    public SkillCandidateComparator(boolean hasTarget, boolean targetIsSelf, boolean targetIsEnemy) {
        this.hasTarget = hasTarget;
        this.targetIsSelf = targetIsSelf;
        this.targetIsEnemy = targetIsEnemy;
    }

    @Override
    public int compare(SkillConfig a, SkillConfig b) {
        int priorityDiff = Integer.compare(targetPriority(a), targetPriority(b));
        if (priorityDiff != 0) {
            return priorityDiff;
        }
        int cooldownDiff = Integer.compare(a.getCooldownTime(), b.getCooldownTime());
        if (cooldownDiff != 0) {
            return cooldownDiff;
        }
        int rangeDiff = Double.compare(b.getCastRange(), a.getCastRange());
        if (rangeDiff != 0) {
            return rangeDiff;
        }
        return Integer.compare(a.getSkillId(), b.getSkillId());
    }

    private int targetPriority(SkillConfig c) {
        if (!hasTarget) {
            if (!c.isRequiresTarget()) {
                return 0;
            }
            if (c.isCanTargetSelf()) {
                return 1;
            }
            return 2;
        }
        if (targetIsSelf) {
            return c.isCanTargetSelf() ? 0 : 1;
        }
        if (targetIsEnemy) {
            if (c.isCanTargetEnemy()) {
                return 0;
            }
            if (!c.isRequiresTarget()) {
                return 1;
            }
            return 2;
        }
        if (c.isCanTargetAlly() || c.isCanTargetSelf()) {
            return 0;
        }
        if (!c.isRequiresTarget()) {
            return 1;
        }
        return 2;
    }
}
