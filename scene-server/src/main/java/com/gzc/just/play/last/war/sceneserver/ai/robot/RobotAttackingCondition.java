package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_Attacking(80009)`锛歱AI->IfAttacking()
 * <p>
 * C++ 璇箟锛氭櫘閫氭敾鍑绘妧鑳?`ifRunning==true`銆?
 * Java 鏈€灏忓榻愶細澶嶇敤鎶€鑳芥€佸揩鐓э紝璁や负鈥滃浜庢妧鑳芥€佷笖 skillId==鏅敾鎶€鑳?1001)鈥濆嵆涓?Attacking銆?
 */
public class RobotAttackingCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    public RobotAttackingCondition(String name) {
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
