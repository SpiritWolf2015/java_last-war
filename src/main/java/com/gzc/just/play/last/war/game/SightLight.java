package com.gzc.just.play.last.war.game;

/**
 * è§éåæºæ¥å£
 * å¯¹åºC++ä¸­çISSightLight
 */
public interface SightLight {
    
    /**
     * è·åè§éXåæ 
     */
    float getSightX();
    
    /**
     * è·åè§éYåæ 
     */
    float getSightY();
    
    /**
     * è·ååæºè·ç¦»
     */
    float getLightDistance();
    
    /**
     * è·åä½ç½®ï¼éè¦å®ç°ç±»æä¾ï¼?
     */
    com.gzc.just.play.last.war.model.Vector3D getPosition();
}
