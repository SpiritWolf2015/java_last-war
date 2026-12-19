package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_TransHome(80010)`：判断当前 running skill 是否为脚本回城技能。
 */
public class RobotTransHomeCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotTransHomeCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead() || !gameUnitQueryService.isInSkillSyncState(unit)) {
            return Result.FAILURE;
        }
        return unit.getSkillSyncSkillId() == RobotAiConstants.TRANS_HOME_SKILL_ID ? Result.SUCCESS : Result.FAILURE;
    }
}
