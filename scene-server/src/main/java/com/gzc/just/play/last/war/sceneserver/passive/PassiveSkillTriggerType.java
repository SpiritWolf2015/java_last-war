package com.gzc.just.play.last.war.sceneserver.passive;

/**
 * 被动技能触发类型（对齐 C++ EPassiveSkillTriggerType）。
 */
public enum PassiveSkillTriggerType {
    NONE,
    HEART_BEAT,
    ATTACK,
    ATTACKED,
    HURTED,
    DIE,
    SKILL_ATTACK,
    USE_SKILL,
    TARGET_DIE,
    NORMAL_ATTACK_CALCULATE_BEFORE,
    NORMAL_ATTACK_CALCULATE_AFTER,
    NORMAL_ATTACK_HURT,
    SKILL_HURT,
    MOVE
}
