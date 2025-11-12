package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.constants.BattleState;
import com.gzc.just.play.last.war.model.Vector3D;

/**
 * 游戏对象基类
 * 对应C++中的CSSGameObject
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
     * 心跳更新
     * @param currentTime 当前时间(毫秒)
     * @param deltaTime 时间间隔(毫秒)
     */
    public abstract void update(long currentTime, long deltaTime);
    
    /**
     * 设置位置
     */
    public void setPosition(Vector3D position) {
        this.position = new Vector3D(position);
    }
    
    /**
     * 设置位置
     */
    public void setPosition(float x, float y, float z) {
        this.position = new Vector3D(x, y, z);
    }
    
    /**
     * 设置方向
     */
    public void setDirection(Vector3D direction) {
        this.direction = new Vector3D(direction);
    }
    
    /**
     * 设置方向
     */
    public void setDirection(float x, float y, float z) {
        this.direction = new Vector3D(x, y, z);
    }
    
    /**
     * 标记为过期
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