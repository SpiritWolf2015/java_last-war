package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * AI状态枚举
 *
 * 定义AI可能的行为状态
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public enum AIState implements InBattlePojo {
    IDLE("空闲", "AI处于空闲状态，没有特定目标"), PATROL("巡逻", "AI在指定区域内巡逻"), COMBAT("战斗", "AI正在与敌人战斗"), CHASE("追击",
        "AI正在追击逃跑的敌人"), RETURN("返回", "AI正在返回巡逻点或出生点"), CASTING("施法",
            "AI正在释放技能"), STUNNED("眩晕", "AI被眩晕，无法行动"), FLEEING("逃跑", "AI正在逃跑"), DEAD("死亡", "AI已死亡，无法执行任何行动");

    private final String name;

    private final String description;

    AIState(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    /**
     * 是否可以移动
     */
    public boolean canMove() {
        return this != STUNNED && this != CASTING && this != DEAD;
    }

    /**
     * 是否可以攻击
     */
    public boolean canAttack() {
        return this != STUNNED && this != CASTING && this != FLEEING && this != DEAD;
    }

    /**
     * 是否可以释放技能
     */
    public boolean canCastSkill() {
        return this != STUNNED && this != CASTING && this != DEAD;
    }

    /**
     * 是否处于战斗状态
     */
    public boolean isInCombat() {
        return this == COMBAT || this == CHASE;
    }
}
