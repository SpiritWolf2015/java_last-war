package com.gzc.just.play.last.war.game;

/**
 * è¢«å¨æè½è§¦åç±»åæä¸?
 */
public enum PassiveSkillType {
    NONE(0, "æ è§¦å?),
    ON_ATTACK(1, "æ»å»æ¶è§¦å?),
    ON_BE_ATTACKED(2, "è¢«æ»å»æ¶è§¦å"),
    ON_KILL(3, "å»ææ¶è§¦å?),
    ON_DIE(4, "æ­»äº¡æ¶è§¦å?),
    ON_SKILL_USED(5, "ä½¿ç¨æè½æ¶è§¦å"),
    ON_HP_LOW(6, "è¡éä½æ¶è§¦å?),
    ON_MP_LOW(7, "é­æ³å¼ä½æ¶è§¦å?),
    ON_BUFF_ADDED(8, "æ·»å Buffæ¶è§¦å?),
    ON_BUFF_REMOVED(9, "ç§»é¤Buffæ¶è§¦å?),
    ON_LEVEL_UP(10, "åçº§æ¶è§¦å?),
    PERIODIC(11, "å¨ææ§è§¦å?),
    ON_CRITICAL(12, "æ´å»æ¶è§¦å?),
    ON_DODGE(13, "éªé¿æ¶è§¦å?),
    ON_STUN(14, "ç©ææ¶è§¦å?),
    ON_HEAL(15, "æ²»çæ¶è§¦å?),
    ON_MOVE(16, "ç§»å¨æ¶è§¦å?);
    
    private final int value;
    private final String description;
    
    PassiveSkillType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static PassiveSkillType fromValue(int value) {
        for (PassiveSkillType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NONE; // é»è®¤æ è§¦å?
    }
}
