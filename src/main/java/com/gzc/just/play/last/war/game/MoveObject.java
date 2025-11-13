package com.gzc.just.play.last.war.game;

/**
 * ç§»å¨å¯¹è±¡æ¥å£
 * å¯¹åºC++ä¸­çISSMoveObject
 */
public interface MoveObject {
    
    /**
     * æ£æ¥æ¯å¦å¯ä»¥ç¢°æ?
     */
    boolean canImpact();
    
    /**
     * è·åç¢°æçä½
     */
    CollisionSphere getCollisionSphere();
    
    /**
     * è·åç¢°æåé
     */
    CollisionVector getCollisionVector();
    
    /**
     * è·åç¢°æåå¾
     */
    int getCollisionRadius();
    
    /**
     * è·åç§»å¨éåº¦
     */
    float getSpeed();
    
    /**
     * è·åç¢°æç±»å
     */
    MoveObjectImpactType getImpactType();
    
    /**
     * å¼å§ç§»å¨æ¶è°ç¨
     */
    void onStartMove(CollisionVector dir);
    
    /**
     * ç§»å¨å®ææ¶è°ç?
     */
    void onMoved(CollisionVector pos);
    
    /**
     * ç§»å¨è¢«é»æ¡æ¶è°ç¨
     */
    void onMoveBlock();
    
    /**
     * æ¹åæ¹åæ¶è°ç?
     */
    void onChangeDir(CollisionVector dir);
    
    /**
     * ç©ææ¶è°ç?
     */
    void onDizziness();
    
    /**
     * åæ¶ç©ææ¶è°ç?
     */
    void onDisDizziness();
}

