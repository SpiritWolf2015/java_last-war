package com.gzc.just.play.last.war.game;

/**
 * 移动状态枚举
 */
public enum MoveState {
    FREE(0, "空闲"),
    RUNNING(1, "移动中"),
    PREPARE_SKILL(2, "准备技能"),
    RELEASING_SKILL(3, "释放技能"),
    USING_SKILL(4, "使用技能中"),
    LASTING_SKILL(5, "持续技能"),
    CONTROLLED(6, "被控制"),
    DEAD(7, "死亡");
    
    private final int value;
    private final String description;
    
    MoveState(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static MoveState fromValue(int value) {
        for (MoveState state : values()) {
            if (state.value == value) {
                return state;
            }
        }
        return FREE; // 默认空闲
    }
}