package com.gzc.just.play.last.war.sceneserver.passive;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 被动技能射程类型（对齐 C++ EPassiveRangeType，FBAll_Const.h:2545-2548）。
 *
 * <p>数值与单位攻击方式 EAttackWay（FBAll_Const.h:2066-2069）的 NEAR=1 / RANGE=2 对齐，
 * 挂载过滤时可直接按数值比较，SHALL NOT 引入映射表或语义化重命名。
 */
@Getter
public enum PassiveSkillRangeType implements InBattlePojo {
    /** 不限制射程（0，对齐 EPassiveRangeType_All）。 */
    ALL(0),

    /** 近战专属（1，对齐 EPassiveRangeType_Near）。 */
    NEAR(1),

    /** 远程专属（2，对齐 EPassiveRangeType_Range）。 */
    RANGE(2);

    private final int value;

    PassiveSkillRangeType(int value) {
        this.value = value;
    }
}
