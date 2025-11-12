package com.gzc.just.play.last.war.game;

/**
 * 技能状态枚举
 */
public enum SkillState {
    FREE(0, "可用"),
    PREPARE(1, "准备中"),
    RELEASING(2, "释放中"),
    USING(3, "使用中"),
    LASTING(4, "持续中"),
    COOLDOWN(5, "冷却中"),
    END(6, "结束");
    
    private final int value;
    private final String description;
    
    SkillState(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static SkillState fromValue(int value) {
        for (SkillState state : values()) {
            if (state.value == value) {
                return state;
            }
        }
        return FREE; // 默认可用
    }
}