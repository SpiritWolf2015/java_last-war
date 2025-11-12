package com.gzc.just.play.last.war.game;

/**
 * 碰撞向量类
 */
public class CollisionVector {
    public float x;
    public float y;
    
    public CollisionVector() {
        this(0, 0);
    }
    
    public CollisionVector(float x, float y) {
        this.x = x;
        this.y = y;
    }
    
    public CollisionVector(CollisionVector other) {
        this(other.x, other.y);
    }
    
    /**
     * 计算与另一个向量的距离
     */
    public float distanceTo(CollisionVector other) {
        float dx = x - other.x;
        float dy = y - other.y;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
    
    /**
     * 向量标准化
     */
    public CollisionVector normalize() {
        float length = (float) Math.sqrt(x * x + y * y);
        if (length == 0) {
            return new CollisionVector();
        }
        return new CollisionVector(x / length, y / length);
    }
    
    @Override
    public String toString() {
        return String.format("(%.2f, %.2f)", x, y);
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        
        CollisionVector that = (CollisionVector) obj;
        return Float.compare(that.x, x) == 0 &&
               Float.compare(that.y, y) == 0;
    }
    
    @Override
    public int hashCode() {
        int result = Float.floatToIntBits(x);
        result = 31 * result + Float.floatToIntBits(y);
        return result;
    }
}