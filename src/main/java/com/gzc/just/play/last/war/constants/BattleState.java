package com.gzc.just.play.last.war.constants;

/**
 * ææç¶ææä¸?
 * å¯¹åºC++ä¸­çESSBattleState
 */
public enum BattleState {
    SELECT_HERO(0, "éè±éé¶æ®?),
    SELECT_RUNE(1, "éç¬¦æé¶æ®?),
    LOADING(2, "å è½½é¶æ®µ"),
    PLAYING(3, "æ¸¸æè¿è¡ä¸?),
    FINISHED(4, "ææç»æ");
    
    private final int value;
    private final String description;
    
    BattleState(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static BattleState fromValue(int value) {
        for (BattleState state : values()) {
            if (state.value == value) {
                return state;
            }
        }
        return SELECT_HERO; // é»è®¤å?
    }
}
