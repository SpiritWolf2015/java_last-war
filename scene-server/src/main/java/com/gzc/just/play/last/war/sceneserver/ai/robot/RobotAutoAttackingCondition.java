package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_AutoAttacking(80037)`：是否处于自动普攻流程。
 * <p>
 * 与 `Attacking(80009)` 的区别：
 * `80037` 看的是"自动普攻运行态是否已启动"，而不是"普攻技能此刻是否正处于 skill sync using 态"。
 */
public class RobotAutoAttackingCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;

    public RobotAutoAttackingCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattlePlayerIntentLookup intentSession = gameUnitQueryService.getPlayerIntent(unit);
        BattleUnitSpaceLookup spaceSession = gameUnitQueryService.getUnitSpace(unit);
        if (intentSession == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        if (!intentSession.isAutoAttacking(playerGuid)) {
            return Result.FAILURE;
        }

        long lockedTarget = unit.getLockedTargetObjGuid();
        GameUnit target = (lockedTarget > 0) ? spaceSession.getUnit(lockedTarget) : null;
        if (target == null || target.isDead() || target.isReliving()
            || !campRelationService.isEnemy(unit.getCamp(), target.getCamp())) {
            intentSession.clearAutoAttack(playerGuid);
            return Result.FAILURE;
        }

        if (gameUnitQueryService.isUnderControl(unit) || unit.isStunned() || unit.isRooted()) {
            intentSession.clearAutoAttack(playerGuid);
            return Result.FAILURE;
        }

        return Result.SUCCESS;
    }
}
