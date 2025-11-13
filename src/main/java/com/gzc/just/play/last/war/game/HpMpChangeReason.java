package com.gzc.just.play.last.war.game;

/**
 * è¡éé­æ³å¼åååå æä¸?
 */
public enum HpMpChangeReason {
    NONE(0, "æ?),
    HURT(1, "åå°ä¼¤å®³"),
    RECOVER(2, "èªç¶åå¤"),
    SKILL(3, "æè½ææ?),
    ITEM(4, "ç©åææ"),
    BUFF(5, "Buffææ"),
    DEBUFF(6, "Debuffææ"),
    LEVEL_UP(7, "åçº§"),
    RESURRECT(8, "å¤æ´»"),
    TURRET(9, "é²å¾¡å¡æ»å?),
    MONSTER(10, "éæªæ»å?),
    MINION(11, "å°åµæ»å»"),
    NEUTRAL(12, "ä¸­ç«åä½æ»å»"),
    EXECUTE(13, "å¤å³"),
    SUICIDE(14, "èªæ");
    
    private final int value;
    private final String description;
    
    HpMpChangeReason(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static HpMpChangeReason fromValue(int value) {
        for (HpMpChangeReason reason : values()) {
            if (reason.value == value) {
                return reason;
            }
        }
        return NONE; // é»è®¤æ åå?
    }
}
