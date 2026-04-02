package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_HeroInSpring(80039)`锛?
 * 鑻遍泟鍦ㄥ嚭鐢熺偣 500 鍗婂緞鍐呮椂鎴愬姛銆?
 */
public class RobotHeroInSpringCondition extends ConditionNode {

    private static final double SPRING_RADIUS2 = 500.0 * 500.0;

    public RobotHeroInSpringCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        HeroRuntime rt = session.getHeroRuntime(unit.getObjectId());
        if (rt == null) {
            return Result.FAILURE;
        }

        double dx = unit.getPosX() - rt.getBornX();
        double dz = unit.getPosZ() - rt.getBornZ();
        return (dx * dx + dz * dz) <= SPRING_RADIUS2 ? Result.SUCCESS : Result.FAILURE;
    }
}
