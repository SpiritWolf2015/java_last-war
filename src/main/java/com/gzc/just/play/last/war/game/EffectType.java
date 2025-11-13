package com.gzc.just.play.last.war.game;

/**
 * ææç±»åæä¸¾
 */
public enum EffectType {
    NONE(0, "æ?),
    CUR_HP(1, "å½åè¡é?),
    MAX_HP(2, "æå¤§è¡é?),
    CUR_MP(3, "å½åé­æ³å?),
    MAX_MP(4, "æå¤§é­æ³å?),
    ATTACK_POWER(5, "æ»å»å?),
    DEFENSE_POWER(6, "é²å¾¡å?),
    MOVE_SPEED(7, "ç§»å¨éåº¦"),
    ATTACK_SPEED(8, "æ»å»éåº¦"),
    CRITICAL_RATE(9, "æ´å»ç?),
    CRITICAL_DAMAGE(10, "æ´å»ä¼¤å®³"),
    INVISIBLE(11, "éèº«"),
    ATTACK_RANGE(12, "æ»å»èå´"),
    LIFE_STEAL(13, "çå½å·å"),
    COOL_DOWN_REDUCTION(14, "å·å´ç¼©å"),
    MAGIC_PENETRATION(15, "æ³æ¯ç©¿é?),
    ARMOR_PENETRATION(16, "æ¤ç²ç©¿é?),
    SPELL_POWER(17, "æ³æ¯å¼ºåº¦"),
    MAGIC_RESIST(18, "é­æ³ææ?),
    HEALTH_REGEN(19, "çå½åå¤"),
    MANA_REGEN(20, "é­æ³åå¤"),
    PHYSICAL_DAMAGE(21, "ç©çä¼¤å®³"),
    MAGIC_DAMAGE(22, "é­æ³ä¼¤å®³");
    
    private final int value;
    private final String description;
    
    EffectType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static EffectType fromValue(int value) {
        for (EffectType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NONE; // é»è®¤æ ææ?
    }
}
