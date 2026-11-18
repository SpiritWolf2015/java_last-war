package com.gzc.just.play.last.war.sceneserver.passive;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 被动技能触发类型（对齐 C++ `EPassiveSkillTriggerType`）。编码查找见 {@link PassiveSkillTriggerTypeService}。
 * <p>
 * 说明：为了让配置/序列化稳定，这里显式固化 code 值域（避免依赖 Java enum ordinal）。
 */
@Getter
public enum PassiveSkillTriggerType implements InBattlePojo {
    NONE(0), HEART_BEAT(1), ATTACK(2), ATTACKED(3), HURTED(4), DIE(5), SKILL_ATTACK(6), USE_SKILL(7), TARGET_DIE(
        8), NORMAL_ATTACK_CALCULATE_BEFORE(
            9), NORMAL_ATTACK_CALCULATE_AFTER(10), NORMAL_ATTACK_HURT(11), SKILL_HURT(12), MOVE(13),

    /** 对齐 C++ 的 EPassiveSkillTriggerType_Max。 */
    MAX(14);

    private final int code;

    PassiveSkillTriggerType(int code) {
        this.code = code;
    }
}
