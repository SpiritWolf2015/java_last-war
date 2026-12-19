package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * Java 侧硬编码兜底树辅助条件：当前仍持有一个有效敌方锁定目标。
 */
public final class RobotHasLockedTargetCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;

    public RobotHasLockedTargetCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = gameUnitQueryService.getUnitLookup(unit);
        if (session == null || unit == null || unit.isDead()) {
            lastResult = Result.FAILURE;
            return lastResult;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            lastResult = Result.FAILURE;
            return lastResult;
        }

        long locked = unit.getLockedTargetObjGuid();
        GameUnit lockedUnit = (locked > 0) ? session.getUnit(locked) : null;
        lastResult = (lockedUnit != null
            && !lockedUnit.isDead()
            && campRelationService.isEnemy(unit.getCamp(), lockedUnit.getCamp()))
                ? Result.SUCCESS
                : Result.FAILURE;
        return lastResult;
    }
}
