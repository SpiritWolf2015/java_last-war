package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_EnemyHeroHPLower(80024)`锛?
 * <pre>
 * parameters[0]锛氭晫鏂硅嫳闆勮閲忕櫨鍒嗘瘮闃堝€硷紙渚嬪 30 琛ㄧず <30%锛?
 * </pre>
 */
public class RobotEnemyHeroHPLowerCondition extends ConditionNode {

    private final int hpPercentThreshold;

    public RobotEnemyHeroHPLowerCondition(String name, int hpPercentThreshold) {
        super(name);
        this.hpPercentThreshold = hpPercentThreshold;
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
        if (target == null || target.isDead() || !target.isHero()) {
            return Result.FAILURE;
        }
        if (!GameObjectCamp.isEnemy(unit.getCamp(), target.getCamp())) {
            return Result.FAILURE;
        }

        int maxHp = Math.max(1, target.getMaxHealth());
        int curHp = Math.max(0, target.getCurrentHealth());
        double percent = (curHp * 100.0) / maxHp;
        return percent < hpPercentThreshold ? Result.SUCCESS : Result.FAILURE;
    }
}
