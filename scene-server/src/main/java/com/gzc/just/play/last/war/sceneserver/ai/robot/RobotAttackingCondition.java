package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_Attacking(80009)`：pAI->IfAttacking()
 * <p>
 * C++ 语义：普通攻击技能 `ifRunning==true`。
 * Java 最小对齐：复用技能态快照，认为“处于技能态且 skillId==普攻技能(1001)”即为 Attacking。
 */
public class RobotAttackingCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;
    public RobotAttackingCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        if (!gameUnitQueryService.isInSkillSyncState(unit)) {
            return Result.FAILURE;
        }
        return unit.getSkillSyncSkillId() == RobotAiConstants.NORMAL_ATTACK_SKILL_ID ? Result.SUCCESS : Result.FAILURE;
    }
}
