package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 为了复用普攻距离口径，但避免直接依赖 condition 的内部实现，做一个小工具。
 */
public final class RobotInAttackRangeConditionFallbackRange {

    /** 普攻技能 ID（对齐宿主常量）。 */
    static double getNormalAttackRangeOrFallback(GameUnit unit, BattleConfigLookup fallback) {
        SkillConfig cfg = RobotBtUtil.skillConfigOf(unit, fallback)
            .getSkillConfig(RobotAiConstants.NORMAL_ATTACK_SKILL_ID);
        if (cfg != null && cfg.getCastRange() > 0f) {
            return cfg.getCastRange();
        }
        return 4.5;
    }
}
