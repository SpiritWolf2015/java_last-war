package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

/**
 * 对齐 C++ `SkillInDist(parameters[0]==1)`：判断锁定目标是否在“普攻距离”内。
 */
public class RobotInAttackRangeCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    private static final double FALLBACK_ATTACK_RANGE = 4.5;

    public RobotInAttackRangeCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = GameUnitUtils.getUnitLookup(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long locked = unit.getLockedTargetObjGuid();
        if (locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (target == null || target.isDead()) {
            return Result.FAILURE;
        }

        double range = FALLBACK_ATTACK_RANGE;
        SkillConfig cfg = RobotBtUtil.skillConfigOf(unit).getSkillConfig(NORMAL_ATTACK_SKILL_ID);
        if (cfg != null && cfg.getCastRange() > 0f) {
            range = cfg.getCastRange();
        }

        double d2 = RobotBtUtil.dist2(unit, target);
        return d2 <= (range * range) ? Result.SUCCESS : Result.FAILURE;

    }
}
