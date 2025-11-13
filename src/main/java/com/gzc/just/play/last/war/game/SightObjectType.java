package com.gzc.just.play.last.war.game;

/**
 * è§éå¯¹è±¡ç±»åæä¸¾
 */
public enum SightObjectType {
    INSENSITIVE(0, "ä¸ææ?),
    SENSITIVE(1, "ææ"),
    HERO(2, "è±é"),
    NPC(3, "NPC"),
    SOLDIER(4, "å°åµ"),
    BUILDING(5, "å»ºç­");
    
    private final int value;
    private final String description;
    
    SightObjectType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static SightObjectType fromValue(int value) {
        for (SightObjectType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return INSENSITIVE; // é»è®¤ä¸ææ?
    }
}
