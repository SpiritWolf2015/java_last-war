package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SkillInDist(parameters[0]==1)`锛氬垽鏂攣瀹氱洰鏍囨槸鍚﹀湪鈥滄櫘鏀昏窛绂烩€濆唴銆?
 */
public class RobotInAttackRangeCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    private static final double FALLBACK_ATTACK_RANGE = 4.5;


    public RobotInAttackRangeCondition(String name) {
        super(name);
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
        if (locked == null || locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (target == null || target.isDead()) {
            return Result.FAILURE;
        }

        double range = FALLBACK_ATTACK_RANGE;
        SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(NORMAL_ATTACK_SKILL_ID);
        if (cfg != null && cfg.getCastRange() > 0f) {
            range = cfg.getCastRange();
        }

        double d2 = RobotBtUtil.dist2(unit, target);
        return d2 <= (range * range) ? Result.SUCCESS : Result.FAILURE;

    }
}
