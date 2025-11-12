package com.gzc.just.play.last.war.game;

/**
 * 视野光源接口
 * 对应C++中的ISSightLight
 */
public interface SightLight {
    
    /**
     * 获取视野X坐标
     */
    float getSightX();
    
    /**
     * 获取视野Y坐标
     */
    float getSightY();
    
    /**
     * 获取光源距离
     */
    float getLightDistance();
    
    /**
     * 获取位置（需要实现类提供）
     */
    com.gzc.just.play.last.war.model.Vector3D getPosition();
}