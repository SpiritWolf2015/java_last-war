package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_UsingSkill(80038)`锛氭槸鍚﹀浜庢柦娉?鎶€鑳芥€併€?
 * <p>
 * Java 渚ф渶灏忓榻愶細浣跨敤 {@link GameUnit#isInSkillSyncState()} 蹇収銆?
 */
public class RobotUsingSkillCondition extends ConditionNode {

    public RobotUsingSkillCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        return unit.isInSkillSyncState() ? Result.SUCCESS : Result.FAILURE;
    }
}
