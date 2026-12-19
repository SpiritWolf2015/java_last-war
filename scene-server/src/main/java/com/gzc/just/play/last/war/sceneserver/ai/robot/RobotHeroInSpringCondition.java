package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_HeroInSpring(80039)`：
 * 英雄在出生点 500 半径内时成功。
 */
public class RobotHeroInSpringCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;
    public RobotHeroInSpringCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattlePlayerIntentLookup session = gameUnitQueryService.getPlayerIntent(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        HeroRuntime rt = session.getHeroRuntime(unit.getObjectId());
        if (rt == null) {
            return Result.FAILURE;
        }

        double dx = unit.getPosX() - rt.getBornX();
        double dz = unit.getPosZ() - rt.getBornZ();
        return (dx * dx + dz * dz) <= RobotAiConsts.SPRING_RADIUS2 ? Result.SUCCESS : Result.FAILURE;
    }
}
