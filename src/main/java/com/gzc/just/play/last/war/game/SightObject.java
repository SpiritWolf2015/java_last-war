package com.gzc.just.play.last.war.game;

/**
 * 视野对象接口
 * 对应C++中的ISSightObject
 */
public interface SightObject {
    
    /**
     * 获取视野对象类型
     */
    SightObjectType getSightObjectType();
    
    /**
     * 检查是否隐身
     */
    boolean isInvisible();
    
    /**
     * 获取视野X坐标
     */
    int getSightPosX();
    
    /**
     * 获取视野Y坐标
     */
    int getSightPosY();
}