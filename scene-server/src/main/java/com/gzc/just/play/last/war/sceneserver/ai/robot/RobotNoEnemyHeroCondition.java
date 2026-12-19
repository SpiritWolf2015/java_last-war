package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_NoEnemyHero(80019)`：
 * 在半径内不存在“敌方 Hero”时返回 SUCCESS。
 */
public class RobotNoEnemyHeroCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;

    /** C++ 语义：parameters[0] * 100。 */
    private final int radiusFactor;

    public RobotNoEnemyHeroCondition(String name, int radiusFactor, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
        this.radiusFactor = radiusFactor;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = gameUnitQueryService.getUnitLookup(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        double r = radiusFactor > 0 ? (double) radiusFactor * 100.0 : 60.0;
        double r2 = r * r;

        for (GameUnit other : session.getAllUnits()) {
            if (other == null || other == unit || other.isDead()) {
                continue;
            }
            if (!gameUnitQueryService.isHero(other)) {
                continue;
            }
            if (!campRelationService.isEnemy(unit.getCamp(), other.getCamp())) {
                continue;
            }
            if (RobotBtUtil.dist2(unit, other) <= r2) {
                return Result.FAILURE;
            }
        }

        return Result.SUCCESS;
    }
}
