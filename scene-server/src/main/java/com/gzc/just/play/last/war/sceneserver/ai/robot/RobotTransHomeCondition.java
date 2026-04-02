package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_TransHome(80010)`锛氭槸鍚﹀浜庡洖鍩庢妧鑳芥祦绋嬨€?
 * <p>
 * Java 渚ф渶灏忓榻愶細鐢?SkillSyncState 蹇収鍒ゆ柇褰撳墠 running skillId 鏄惁涓烘寚瀹氭妧鑳姐€?
 */
public class RobotTransHomeCondition extends ConditionNode {

    private final int transHomeSkillId;

    public RobotTransHomeCondition(String name, int transHomeSkillId) {
        super(name);
        this.transHomeSkillId = transHomeSkillId;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        if (transHomeSkillId <= 0) {
            return Result.FAILURE;
        }
        if (!unit.isInSkillSyncState()) {
            return Result.FAILURE;
        }
        return unit.getSkillSyncSkillId() == transHomeSkillId ? Result.SUCCESS : Result.FAILURE;
    }
}
