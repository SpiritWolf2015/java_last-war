package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.constants.BattleState;
import com.gzc.just.play.last.war.model.Vector3D;

/**
 * æ¸¸æå¯¹è±¡åºç±»
 * å¯¹åºC++ä¸­çCSSGameObject
 */
public abstract class GameObject {
    protected long guid;
    protected int objectId;
    protected long masterGuid;
    protected Vector3D position;
    protected Vector3D direction;
    protected boolean expired;
    
    public GameObject(long guid, int objectId, long masterGuid) {
        this.guid = guid;
        this.objectId = objectId;
        this.masterGuid = masterGuid;
        this.position = new Vector3D();
        this.direction = new Vector3D();
        this.expired = false;
    }
    
    /**
     * å¿è·³æ´æ°
     * @param currentTime å½åæ¶é´(æ¯«ç§)
     * @param deltaTime æ¶é´é´é(æ¯«ç§)
     */
    public abstract void update(long currentTime, long deltaTime);
    
    /**
     * è®¾ç½®ä½ç½®
     */
    public void setPosition(Vector3D position) {
        this.position = new Vector3D(position);
    }
    
    /**
     * è®¾ç½®ä½ç½®
     */
    public void setPosition(float x, float y, float z) {
        this.position = new Vector3D(x, y, z);
    }
    
    /**
     * è®¾ç½®æ¹å
     */
    public void setDirection(Vector3D direction) {
        this.direction = new Vector3D(direction);
    }
    
    /**
     * è®¾ç½®æ¹å
     */
    public void setDirection(float x, float y, float z) {
        this.direction = new Vector3D(x, y, z);
    }
    
    /**
     * æ è®°ä¸ºè¿æ?
     */
    public void setExpired(boolean expired) {
        this.expired = expired;
    }
    
    // Getters
    public long getGuid() {
        return guid;
    }
    
    public int getObjectId() {
        return objectId;
    }
    
    public long getMasterGuid() {
        return masterGuid;
    }
    
    public Vector3D getPosition() {
        return position;
    }
    
    public Vector3D getDirection() {
        return direction;
    }
    
    public boolean isExpired() {
        return expired;
    }
}
