package com.gzc.just.play.last.war.sceneserver.skill;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 技能状态枚举。谓词判定见 {@link SkillStateService}。
 *
 * 对应C++中的ESkillState
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
@Getter
public enum SkillState implements InBattlePojo {

    /** 空闲状态 - 技能未在使用 */
    FREE("空闲", 0),

    /** 准备中 - 技能前摇阶段 */
    PREPARING("准备中", 1),

    /** 释放中 - 技能释放阶段 */
    RELEASING("释放中", 2),

    /** 使用中 - 技能使用阶段 */
    USING("使用中", 3),

    /** 持续中 - 技能持续效果阶段 */
    LASTING("持续中", 4),

    /** 结束 - 技能结束状态 */
    END("结束", 5);

    private final String name;

    private final int value;

    SkillState(String name, int value) {
        this.name = name;
        this.value = value;
    }
}
