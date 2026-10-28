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
            double range = RobotInAttackRangeConditionFallbackRange.getNormalAttackRangeOrFallback(unit);
            return d2 > range * range ? Result.SUCCESS : Result.FAILURE;
        }

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        // 对齐 C++ `parameters[0] == 2`：只保留"超出施法距离"的候选技能。
        if (mode == 2) {
            java.util.List<Integer> candidates = mem.getCandidates();
            if (candidates == null || candidates.isEmpty()) {
                mem.clearSelected();
                return Result.FAILURE;
            }

            java.util.ArrayList<Integer> outOfRange = new java.util.ArrayList<>();
            SkillConfigManager cfgMgr = RobotBtUtil.skillConfigOf(unit);
            for (Integer idObj : candidates) {
                int id = idObj != null ? idObj : 0;
                if (id <= 0) {
                    continue;
                }
                SkillConfig cfg = cfgMgr.getSkillConfig(id);
                if (cfg == null) {
                    continue;
                }
                float r = cfg.getCastRange();
                if (r <= 0f) {
                    continue;
                }
                double r2 = (double) r * (double) r;
                if (d2 > r2) {
                    outOfRange.add(id);
                }
            }

            mem.setCandidates(outOfRange, mem.getLastPrepareAtMillis());
            mem.setSelectedSkillId(outOfRange.isEmpty() ? 0 : outOfRange.get(0));
            return outOfRange.isEmpty() ? Result.FAILURE : Result.SUCCESS;
        }

        // Java fallback 树仍保留 mode!=1/2 的 selectedSkill 判距兜底，避免一次性改坏现有分支。
        int skillId = mem.getSelectedSkillId();
        if (skillId <= 0) {
            SkillConfig cfg = RobotBtUtil.skillConfigOf(unit).getSkillConfig(NORMAL_ATTACK_SKILL_ID);
            float r = (cfg != null && cfg.getCastRange() > 0f) ? cfg.getCastRange() : 4.5f;
            return d2 > (double) r * (double) r ? Result.SUCCESS : Result.FAILURE;
        }

        SkillConfig cfg = RobotBtUtil.skillConfigOf(unit).getSkillConfig(skillId);
        if (cfg == null) {
            return Result.FAILURE;
        }

        float r = cfg.getCastRange();
        if (r <= 0f) {
            return Result.FAILURE;
        }

        double r2 = (double) r * (double) r;
        return d2 > r2 ? Result.SUCCESS : Result.FAILURE;

    }

    /**
     * 为了复用普攻距离口径，但避免直接依赖 condition 的内部实现，做一个小工具。
     */
    private static final class RobotInAttackRangeConditionFallbackRange {
        private static double getNormalAttackRangeOrFallback(GameUnit unit) {
            SkillConfig cfg = RobotBtUtil.skillConfigOf(unit).getSkillConfig(NORMAL_ATTACK_SKILL_ID);
            if (cfg != null && cfg.getCastRange() > 0f) {
                return cfg.getCastRange();
            }
            return 4.5;
        }
    }
}
