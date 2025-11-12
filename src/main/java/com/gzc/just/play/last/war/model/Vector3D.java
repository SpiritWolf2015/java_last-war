package com.gzc.just.play.last.war.model;

/**
 * 3D向量类
 * 对应C++中的CVector3D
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
     * 清零向量
     */
    public void clear() {
        x = y = z = 0;
    }
    
    /**
     * 向量加法
     */
    public Vector3D add(Vector3D other) {
        return new Vector3D(x + other.x, y + other.y, z + other.z);
    }
    
    /**
     * 向量减法
     */
    public Vector3D subtract(Vector3D other) {
        return new Vector3D(x - other.x, y - other.y, z - other.z);
    }
    
    /**
     * 向量乘以标量
     */
    public Vector3D multiply(float scalar) {
        return new Vector3D(x * scalar, y * scalar, z * scalar);
    }
    
    /**
     * 计算向量长度
     */
    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
    
    /**
     * 计算两点之间距离
     */
    public float distanceTo(Vector3D other) {
        return subtract(other).length();
    }
    
    /**
     * 标准化向量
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
     * 获取X坐标
     */
    public float getX() {
        return x;
    }
    
    /**
     * 获取Y坐标
     */
    public float getY() {
        return y;
    }
    
    /**
     * 获取Z坐标
     */
    public float getZ() {
        return z;
    }
    
    /**
     * 获取Y坐标（兼容int类型）
     */
    public int getYInt() {
        return (int) y;
    }
    
    /**
     * 获取X坐标（兼容int类型）
     */
    public int getXInt() {
        return (int) x;
    }
}