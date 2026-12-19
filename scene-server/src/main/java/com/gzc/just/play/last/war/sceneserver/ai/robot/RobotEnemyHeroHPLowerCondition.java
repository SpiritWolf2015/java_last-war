package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_EnemyHeroHPLower(80024)`：
 * <pre>
 * parameters[0]：敌方英雄血量百分比阈值（例如 30 表示 <30%）
 * </pre>
 */
public class RobotEnemyHeroHPLowerCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;

    private final int hpPercentThreshold;

    public RobotEnemyHeroHPLowerCondition(String name, int hpPercentThreshold, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
        this.hpPercentThreshold = hpPercentThreshold;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = gameUnitQueryService.getUnitLookup(unit);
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
        if (target == null || target.isDead() || !gameUnitQueryService.isHero(target)) {
            return Result.FAILURE;
        }
        if (!campRelationService.isEnemy(unit.getCamp(), target.getCamp())) {
            return Result.FAILURE;
        }

        int maxHp = Math.max(1, target.getMaxHealth());
        int curHp = Math.max(0, target.getCurrentHealth());
        double percent = (curHp * 100.0) / maxHp;
        return percent < hpPercentThreshold ? Result.SUCCESS : Result.FAILURE;
    }
}
