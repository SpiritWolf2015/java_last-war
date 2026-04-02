package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_AutoAttacking(80037)`锛氭槸鍚﹀浜庤嚜鍔ㄦ櫘鏀绘祦绋嬨€?
 * <p>
 * Java 渚ф渶灏忓榻愶細鑻ュ浜庢妧鑳芥€佷笖 skillId==鏅敾鎶€鑳斤紝鍒欒涓哄湪鑷姩鏅敾銆?
 */
public class RobotAutoAttackingCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    public RobotAutoAttackingCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        if (!unit.isInSkillSyncState()) {
            return Result.FAILURE;
        }
        return unit.getSkillSyncSkillId() == NORMAL_ATTACK_SKILL_ID ? Result.SUCCESS : Result.FAILURE;
    }
}
