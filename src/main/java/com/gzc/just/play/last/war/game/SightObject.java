package com.gzc.just.play.last.war.game;

/**
 * è§éå¯¹è±¡æ¥å£
 * å¯¹åºC++ä¸­çISSightObject
 */
public interface SightObject {
    
    /**
     * è·åè§éå¯¹è±¡ç±»å
     */
    SightObjectType getSightObjectType();
    
    /**
     * æ£æ¥æ¯å¦éèº?
     */
    boolean isInvisible();
    
    /**
     * è·åè§éXåæ 
     */
    int getSightPosX();
    
    /**
     * è·åè§éYåæ 
     */
    int getSightPosY();
}
