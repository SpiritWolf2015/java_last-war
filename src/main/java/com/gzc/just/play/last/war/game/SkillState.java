package com.gzc.just.play.last.war.game;

/**
 * æè½ç¶ææä¸?
 */
public enum SkillState {
    FREE(0, "å¯ç¨"),
    PREPARE(1, "åå¤ä¸?),
    RELEASING(2, "éæ¾ä¸?),
    USING(3, "ä½¿ç¨ä¸?),
    LASTING(4, "æç»­ä¸?),
    COOLDOWN(5, "å·å´ä¸?),
    END(6, "ç»æ");
    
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
        return FREE; // é»è®¤å¯ç¨
    }
}
