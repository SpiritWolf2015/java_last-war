package com.gzc.just.play.last.war.game;

/**
 * 碰撞球体类
 */
public class CollisionSphere {
    private CollisionVector center;
    private float radius;
    
    public CollisionSphere(CollisionVector center, float radius) {
        this.center = center;
        this.radius = radius;
    }
    
    /**
     * 检查与另一个球体是否碰撞
     */
    public boolean intersects(CollisionSphere other) {
        float distance = center.distanceTo(other.center);
        return distance <= (radius + other.radius);
    }
    
    // Getters and Setters
    public CollisionVector getCenter() {
        return center;
    }
    
    public void setCenter(CollisionVector center) {
        this.center = center;
    }
    
    public float getRadius() {
        return radius;
    }
    
    public void setRadius(float radius) {
        this.radius = radius;
    }
}