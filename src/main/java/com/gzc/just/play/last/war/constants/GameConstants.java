package com.gzc.just.play.last.war.constants;

/**
 * æ¸¸æå¸¸éå®ä¹
 */
public class GameConstants {
    // ææç¸å³å¸¸é
    public static final int SELECT_HERO_TIME = 60000; // éè±éæ¶é?æ¯«ç§)
    public static final int SELECT_RUNE_TIME = 10000; // éç¬¦ææ¶é?æ¯«ç§)
    public static final int LOAD_TIME = 10000; // å è½½æ¶é´(æ¯«ç§)
    
    // ææç¸å³å¸¸é
    public static final int MAX_USERS_IN_BATTLE = 10; // ææä¸­æå¤§ç¨æ·æ°
    public static final int MAX_HERO_REBORN_TIMES = 3; // è±éæå¤§å¤æ´»æ¬¡æ?
    public static final int INITIAL_GOLD = 500; // åå§éå¸
    public static final int MAX_GOODS_COUNT = 6; // æå¤§è£å¤æ°é?
    public static final int MAX_BUFFS = 32; // æå¤§Buffæ°é
    
    // ææå¾ªç¯ç¸å³
    public static final int BATTLE_TPS = 20; // æææ¯ç§æ´æ°æ¬¡æ°
    public static final int BATTLE_TICK_INTERVAL = 1000 / BATTLE_TPS; // æææ´æ°é´é(æ¯«ç§)
    
    // ç§ææé å½æ°ï¼é²æ­¢å®ä¾å?
    private GameConstants() {}
}
