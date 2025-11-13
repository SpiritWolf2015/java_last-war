package com.gzc.just.play.last.war.game;

/**
 * ç¢°æçä½ç±?
 */
public class CollisionSphere {
    private CollisionVector center;
    private float radius;
    
    public CollisionSphere(CollisionVector center, float radius) {
        this.center = center;
        this.radius = radius;
    }
    
    /**
     * æ£æ¥ä¸å¦ä¸ä¸ªçä½æ¯å¦ç¢°æ?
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
