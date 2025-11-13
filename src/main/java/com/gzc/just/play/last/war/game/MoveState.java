package com.gzc.just.play.last.war.game;

/**
 * ç§»å¨ç¶ææä¸?
 */
public enum MoveState {
    FREE(0, "ç©ºé²"),
    RUNNING(1, "ç§»å¨ä¸?),
    PREPARE_SKILL(2, "åå¤æè?),
    RELEASING_SKILL(3, "éæ¾æè?),
    USING_SKILL(4, "ä½¿ç¨æè½ä¸­"),
    LASTING_SKILL(5, "æç»­æè?),
    CONTROLLED(6, "è¢«æ§å?),
    DEAD(7, "æ­»äº¡");
    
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
        return FREE; // é»è®¤ç©ºé²
    }
}
