package com.gzc.just.play.last.war.model;

/**
 * 3Dåéç±?
 * å¯¹åºC++ä¸­çCVector3D
 */
public class Vector3D {
    public float x;
    public float y;
    public float z;
    
    public Vector3D() {
        this(0, 0, 0);
    }
    
    public Vector3D(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }
    
    public Vector3D(Vector3D other) {
        this(other.x, other.y, other.z);
    }
    
    /**
     * æ¸é¶åé
     */
    public void clear() {
        x = y = z = 0;
    }
    
    /**
     * åéå æ³
     */
    public Vector3D add(Vector3D other) {
        return new Vector3D(x + other.x, y + other.y, z + other.z);
    }
    
    /**
     * åéåæ³
     */
    public Vector3D subtract(Vector3D other) {
        return new Vector3D(x - other.x, y - other.y, z - other.z);
    }
    
    /**
     * åéä¹ä»¥æ é
     */
    public Vector3D multiply(float scalar) {
        return new Vector3D(x * scalar, y * scalar, z * scalar);
    }
    
    /**
     * è®¡ç®åéé¿åº¦
     */
    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
    
    /**
     * è®¡ç®ä¸¤ç¹ä¹é´è·ç¦»
     */
    public float distanceTo(Vector3D other) {
        return subtract(other).length();
    }
    
    /**
     * æ åååé?
     */
    public Vector3D normalize() {
        float len = length();
        if (len == 0) {
            return new Vector3D();
        }
        return new Vector3D(x / len, y / len, z / len);
    }
    
    @Override
    public String toString() {
        return String.format("(%.2f, %.2f, %.2f)", x, y, z);
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        
        Vector3D vector3D = (Vector3D) obj;
        return Float.compare(vector3D.x, x) == 0 &&
               Float.compare(vector3D.y, y) == 0 &&
               Float.compare(vector3D.z, z) == 0;
    }
    
    @Override
    public int hashCode() {
        int result = Float.floatToIntBits(x);
        result = 31 * result + Float.floatToIntBits(y);
        result = 31 * result + Float.floatToIntBits(z);
        return result;
    }
    
    /**
     * è·åXåæ 
     */
    public float getX() {
        return x;
    }
    
    /**
     * è·åYåæ 
     */
    public float getY() {
        return y;
    }
    
    /**
     * è·åZåæ 
     */
    public float getZ() {
        return z;
    }
    
    /**
     * è·åYåæ ï¼å¼å®¹intç±»åï¼?
     */
    public int getYInt() {
        return (int) y;
    }
    
    /**
     * è·åXåæ ï¼å¼å®¹intç±»åï¼?
     */
    public int getXInt() {
        return (int) x;
    }
}
