package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;




/**
 * 对齐 C++ `SSBTreeCon_SkillOutDist(80022)`：技能/普攻是否“距离外”。
 * <p>
 * 语义：常用于驱动“追击/走位”分支：当距离外时返回 SUCCESS。
 */
public class RobotSkillOutDistCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    /** parameters[0]==1 表示按普攻距离判断（对齐 C++ SkillInDist 的特殊分支）。 */
    private final int mode;

    public RobotSkillOutDistCondition(String name, int mode) {
        super(name);
        this.mode = mode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Long locked = session.getLockedTarget(playerGuid);
        GameUnit target = (locked != null && locked > 0) ? session.getUnit(locked) : null;
        boolean hasValidTarget = target != null && !target.isDead();

        // self/no-target：没有锁定目标时，不驱动“追击/走位”。
        if (!hasValidTarget) {
            return Result.FAILURE;
        }

        double d2 = RobotBtUtil.dist2(unit, target);


        // 普攻距离外
        if (mode == 1) {
            double range = RobotInAttackRangeConditionFallbackRange.getNormalAttackRangeOrFallback();
            return d2 > range * range ? Result.SUCCESS : Result.FAILURE;
        }

        // 取已选技能（来自 PrepareSkill/NotCD/InDist 链）
        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        int skillId = mem != null ? mem.getSelectedSkillId() : 0;
        if (skillId <= 0) {
            // 兜底：若没有选中的技能，则以普攻距离为近似，避免永远 FAILURE。
            SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(NORMAL_ATTACK_SKILL_ID);
            float r = (cfg != null && cfg.getCastRange() > 0f) ? cfg.getCastRange() : 4.5f;
            return d2 > (double) r * (double) r ? Result.SUCCESS : Result.FAILURE;
        }

        SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(skillId);
        if (cfg == null) {
            return Result.FAILURE;
        }

        float r = cfg.getCastRange();
        if (r <= 0f) {
            // 无距离限制技能：视为不需要追击
            return Result.FAILURE;
        }

        double r2 = (double) r * (double) r;
        return d2 > r2 ? Result.SUCCESS : Result.FAILURE;
    }

    /**
     * 为了复用普攻距离口径，但避免直接依赖 condition 的内部实现，做一个小工具。
     */
    private static final class RobotInAttackRangeConditionFallbackRange {
        private static double getNormalAttackRangeOrFallback() {
            SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(NORMAL_ATTACK_SKILL_ID);
            if (cfg != null && cfg.getCastRange() > 0f) {
                return cfg.getCastRange();
            }
            return 4.5;
        }
    }
}
