package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;

/**
 * 对齐 C++ `SSBTreeCon_TransHome(80010)`：判断当前 running skill 是否为脚本回城技能。
 */
public class RobotTransHomeCondition extends ConditionNode {

    public RobotTransHomeCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead() || !GameUnitService.isInSkillSyncState(unit)) {
            return Result.FAILURE;
        }
        return unit.getSkillSyncSkillId() == RobotAiConstants.TRANS_HOME_SKILL_ID ? Result.SUCCESS : Result.FAILURE;
    }
}
