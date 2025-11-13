package com.gzc.just.play.last.war.constants;

/**
 * ææç±»åæä¸¾
 * å¯¹åºC++ä¸­çEBattleType
 */
public enum BattleType {
    FREE(0, "èªç±ä¸?),
    ROOM(1, "æ¿é´ä¸?),
    MATCH(2, "å¹éä¸?),
    GUIDE1(3, "å¼å¯¼1ä¸?),
    GUIDE2(4, "å¼å¯¼2ä¸?);
    
    private final int value;
    private final String description;
    
    BattleType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static BattleType fromValue(int value) {
        for (BattleType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return FREE; // é»è®¤å?
    }
}
