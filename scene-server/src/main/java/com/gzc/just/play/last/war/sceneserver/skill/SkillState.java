package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 技能状态枚举
 *
 * 对应C++中的ESkillState
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public enum SkillState implements InBattlePojo {

    /**
     * 空闲状态 - 技能未在使用
     */
    FREE("空闲", 0),

    /**
     * 准备中 - 技能前摇阶段
     */
    PREPARING("准备中", 1),

    /**
     * 释放中 - 技能释放阶段
     */
    RELEASING("释放中", 2),

    /**
     * 使用中 - 技能使用阶段
     */
    USING("使用中", 3),

    /**
     * 持续中 - 技能持续效果阶段
     */
    LASTING("持续中", 4),

    /**
     * 结束 - 技能结束状态
     */
    END("结束", 5);

    private final String name;

    private final int value;

    SkillState(String name, int value) {
        this.name = name;
        this.value = value;
    }

    public String getName() {
        return name;
    }

    public int getValue() {
        return value;
    }

    /**
     * 根据值获取状态
     */
    public static SkillState fromValue(int value) {
        for (SkillState state : values()) {
            if (state.value == value) {
                return state;
            }
        }
        return FREE;
    }

    /**
     * 是否为运行状态
     */
    public boolean isRunning() {
        return this != FREE && this != END;
    }

    /**
     * 是否可以被中断
     */
    public boolean canBeInterrupted() {
        return this == PREPARING || this == RELEASING;
    }

    @Override
    public String toString() {
        return name + "(" + value + ")";
    }
}
