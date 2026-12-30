package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SkillInDist(parameters[0]==1)`：判断锁定目标是否在“普攻距离”内。
 */
public class RobotInAttackRangeCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;
    private final GameUnitQueryService gameUnitQueryService;
    public RobotInAttackRangeCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = unit.getBattleSession();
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

        double range = RobotAiConsts.FALLBACK_ATTACK_RANGE;
        SkillConfig cfg = RobotBtUtil.skillConfigOf(unit, configLookup)
            .getSkillConfig(RobotAiConstants.NORMAL_ATTACK_SKILL_ID);
        if (cfg != null && cfg.getCastRange() > 0f) {
            range = cfg.getCastRange();
        }

        double d2 = RobotBtUtil.dist2(unit, target);
        return d2 <= (range * range) ? Result.SUCCESS : Result.FAILURE;

    }
}
