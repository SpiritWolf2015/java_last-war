package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 机器人 AI 的共享常量。
 */
public final class RobotAiConstants implements InBattlePojo {

    /** 对齐 C++ `c_transHomeSkillID`。 */
    public static final int TRANS_HOME_SKILL_ID = 100001;

    /** 对齐 C++ 普攻技能槽位。 */
    public static final int NORMAL_ATTACK_SKILL_ID = 1001;

    private RobotAiConstants() {
    }
}
