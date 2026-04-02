package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.Set;

/**
 * 瀵归綈 C++ `SSBTreeCon_FriendHeroHurted(80020)`锛?
 * 鍗婂緞鍐呭瓨鍦ㄢ€滄渶杩?3 绉掕鑻遍泟浼ゅ杩団€濈殑鍙嬫柟鑻遍泟锛屽垯閿佸畾璇ユ晫鏂硅嫳闆勫苟杩斿洖鎴愬姛銆?
 */
public class RobotFriendHeroHurtedCondition extends ConditionNode {

    private static final long HURT_WINDOW_MS = 3000;
    private final int radiusFactor;

    public RobotFriendHeroHurtedCondition(String name, int radiusFactor) {
        super(name);
        this.radiusFactor = Math.max(0, radiusFactor);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead() || !unit.isHero()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(session, unit);
        double radius = radiusFactor * 100.0;
        double r2 = radius * radius;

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
            if (RobotBtUtil.dist2(unit, around) > r2) {
                continue;
            }

            Set<Long> heroAttackers = around.getRecentHeroAttackerObjGuidsForRobotAi(HURT_WINDOW_MS, now);
            for (Long attackerGuid : heroAttackers) {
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
                session.setLockedTarget(playerGuid, enemy.getObjectId());
                return Result.SUCCESS;
            }
        }
        return Result.FAILURE;
    }
}

