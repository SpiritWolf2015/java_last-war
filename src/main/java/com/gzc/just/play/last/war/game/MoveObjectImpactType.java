package com.gzc.just.play.last.war.game;

/**
 * ç§»å¨å¯¹è±¡ç¢°æç±»åæä¸¾
 */
public enum MoveObjectImpactType {
    NONE(0, "æ ç¢°æ?),
    INDIVIDUAL(1, "ä¸ªä½"),
    GROUP(2, "ç¾¤ä½"),
    ALL(3, "å¨ä½");
    
    private final int value;
    private final String description;
    
    MoveObjectImpactType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static MoveObjectImpactType fromValue(int value) {
        for (MoveObjectImpactType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NONE; // é»è®¤æ ç¢°æ?
    }
}
