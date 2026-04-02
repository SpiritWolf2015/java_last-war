package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_HeroNumLower(80011)`锛?
 * 鍦ㄥ崐寰勫唴缁熻鍙屾柟鑻遍泟鏁伴噺锛宖riendHero < enemyHero 杩斿洖 SUCCESS銆?
 */
public class RobotHeroNumLowerCondition extends ConditionNode {

    /** C++ 璇箟锛歱arameters[0] * 100銆?*/
    private final int radiusFactor;

    public RobotHeroNumLowerCondition(String name, int radiusFactor) {
        super(name);
        this.radiusFactor = radiusFactor;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        double r = radiusFactor > 0 ? (double) radiusFactor * 100.0 : 60.0;
        double r2 = r * r;

        int friendHero = 0;
        int enemyHero = 0;
        for (GameUnit other : session.getAllUnits()) {
            if (other == null || other.isDead() || !other.isHero()) {
                continue;
            }
            if (RobotBtUtil.dist2(unit, other) > r2) {
                continue;
            }
            if (GameObjectCamp.isEnemy(unit.getCamp(), other.getCamp())) {
                enemyHero++;
            } else {
                friendHero++;
            }
        }

        return friendHero < enemyHero ? Result.SUCCESS : Result.FAILURE;
    }
}
