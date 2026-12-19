package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_CheckAttackTarget(80043)`：
 * 当前攻击目标存在，且与 LockedTarget 一致时成功。
 */
public class RobotCheckAttackTargetCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;
    public RobotCheckAttackTargetCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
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

        long attackTarget = unit.getCurrentAttackerObjGuid();
        if (attackTarget <= 0 && gameUnitQueryService.isInSkillSyncState(unit)
            && unit.getSkillSyncSkillId() == RobotAiConstants.NORMAL_ATTACK_SKILL_ID) {
            attackTarget = unit.getSkillSyncTargetGuid();
        }

        return attackTarget > 0 && attackTarget == locked ? Result.SUCCESS : Result.FAILURE;
    }
}
