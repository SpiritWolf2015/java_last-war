package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.HashSet;
import java.util.Set;

/**
 * 瀵归綈 C++ `SSBTreeCon_EnemyHeroAttackFriendHero(80021)`锛?
 * 鑻モ€滄敾鍑昏繃鍙嬫柟鑻遍泟锛? 绉掑唴锛夌殑鏁屾柟鑻遍泟鈥濊繘鍏ヨ瀵熷崐寰勶紝鍒欒繑鍥炴垚鍔熴€?
 */
public class RobotEnemyHeroAttackFriendHeroCondition extends ConditionNode {

    private static final long HURT_WINDOW_MS = 3000;
    private final int radiusFactor;

    public RobotEnemyHeroAttackFriendHeroCondition(String name, int radiusFactor) {
        super(name);
        this.radiusFactor = Math.max(0, radiusFactor);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead() || !unit.isHero()) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(session, unit);
        double watchRadius = radiusFactor * 100.0;
        double watchR2 = watchRadius * watchRadius;
        double scanRadius = watchRadius + 1000.0;
        double scanR2 = scanRadius * scanRadius;

        Set<Long> enemyHeroAttackers = new HashSet<>();

        for (GameUnit around : session.getAllUnits()) {
            if (around == null || around == unit || around.isDead()) {
                continue;
            }
            if (!around.isHero()) {
                continue;
            }
            if (GameObjectCamp.isEnemy(unit.getCamp(), around.getCamp())) {
                continue;
            }
            if (RobotBtUtil.dist2(unit, around) > scanR2) {
                continue;
            }
            enemyHeroAttackers.addAll(around.getRecentHeroAttackerObjGuidsForRobotAi(HURT_WINDOW_MS, now));
        }

        for (Long attackerGuid : enemyHeroAttackers) {
            if (attackerGuid == null || attackerGuid <= 0) {
                continue;
            }
            GameUnit enemy = session.getUnit(attackerGuid);
            if (enemy == null || enemy.isDead() || !enemy.isHero()) {
                continue;
            }
            if (!GameObjectCamp.isEnemy(unit.getCamp(), enemy.getCamp())) {
                continue;
            }
            if (RobotBtUtil.dist2(unit, enemy) <= watchR2) {
                return Result.SUCCESS;
            }
        }

        return Result.FAILURE;
    }
}

