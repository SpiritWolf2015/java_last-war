package com.gzc.just.play.last.war.sceneserver.gameobject.base;

/**
 * 三维向量类 - 增强版，包含所有被引用的方法
 */
public class Vector3 {
    public static final Vector3 ZERO = new Vector3(0.0, 0.0, 0.0);

    public double x;
    public double y;
    public double z;
    
    public Vector3() {
        this.x = 0.0;
        this.y = 0.0;
        this.z = 0.0;
    }
    
    public Vector3(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }
    
    /**
     * 设置坐标
     */
    public void set(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }
    
    /**
     * 缩放向量
     */
    public Vector3 scale(float scalar) {
        return new Vector3(this.x * scalar, this.y * scalar, this.z * scalar);
    }

    public Vector3 multiply(float scalar) {
        return scale(scalar);
    }

    public Vector3 multiply(double scalar) {
        return new Vector3(this.x * scalar, this.y * scalar, this.z * scalar);
    }

    /**
     * 返回标准化后的新向量（不修改当前对象）
     */
    public Vector3 normalized() {
        Vector3 v = new Vector3(this.x, this.y, this.z);
        v.normalize();
        return v;
    }
    
    /**
     * 获取X坐标
     */
    public double getX() {
        return x;
    }
    
    /**
     * 获取Y坐标
     */
    public double getY() {
        return y;
    }
    
    /**
     * 获取Z坐标
     */
    public double getZ() {
        return z;
    }
    
    /**
     * 获取长度
     */
    public double length() {
        return Math.sqrt(x * x + y * y + z * z);
    }
    
    /**
     * 标准化
     */
    public void normalize() {
        double len = length();
        if (len > 0) {
            x /= len;
            y /= len;
            z /= len;
        }
    }
    
    @Override
    public String toString() {
        return String.format("(%.2f, %.2f, %.2f)", x, y, z);
    }
}