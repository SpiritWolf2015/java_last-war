package com.gzc.just.play.last.war.game;

/**
 * 移动对象接口
 * 对应C++中的ISSMoveObject
 */
public interface MoveObject {
    
    /**
     * 检查是否可以碰撞
     */
    boolean canImpact();
    
    /**
     * 获取碰撞球体
     */
    CollisionSphere getCollisionSphere();
    
    /**
     * 获取碰撞向量
     */
    CollisionVector getCollisionVector();
    
    /**
     * 获取碰撞半径
     */
    int getCollisionRadius();
    
    /**
     * 获取移动速度
     */
    float getSpeed();
    
    /**
     * 获取碰撞类型
     */
    MoveObjectImpactType getImpactType();
    
    /**
     * 开始移动时调用
     */
    void onStartMove(CollisionVector dir);
    
    /**
     * 移动完成时调用
     */
    void onMoved(CollisionVector pos);
    
    /**
     * 移动被阻挡时调用
     */
    void onMoveBlock();
    
    /**
     * 方向改变时调用
     */
    void onChangeDir(CollisionVector dir);
    
    /**
     * 眩晕时调用
     */
    void onDizziness();
    
    /**
     * 取消眩晕时调用
     */
    void onDisDizziness();
}

