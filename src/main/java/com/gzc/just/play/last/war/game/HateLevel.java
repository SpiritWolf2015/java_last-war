package com.gzc.just.play.last.war.game;

/**
 * ä»æ¨ç­çº§æä¸¾
 */
public enum HateLevel {
    NONE(0, "æ ä»æ?),
    LOW(1, "ä½ä»æ?),
    MEDIUM(2, "ä¸­ç­ä»æ¨"),
    HIGH(3, "é«ä»æ?),
    HIGHEST(4, "æé«ä»æ?);
    
    private final int value;
    private final String description;
    
    HateLevel(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static HateLevel fromValue(int value) {
        for (HateLevel level : values()) {
            if (level.value == value) {
                return level;
            }
        }
        return NONE; // é»è®¤æ ä»æ?
    }
}
