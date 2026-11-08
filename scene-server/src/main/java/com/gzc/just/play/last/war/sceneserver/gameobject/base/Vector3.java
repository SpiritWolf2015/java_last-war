package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 三维向量类 - 增强版，包含常用向量运算。
 */
public class Vector3 implements InBattlePojo {
    public static final Vector3 ZERO = new Vector3(0.0, 0.0, 0.0);

    public static final Vector3 ONE = new Vector3(1.0, 1.0, 1.0);

    public static final Vector3 UP = new Vector3(0.0, 1.0, 0.0);

    public static final Vector3 DOWN = new Vector3(0.0, -1.0, 0.0);

    public static final Vector3 RIGHT = new Vector3(1.0, 0.0, 0.0);

    public static final Vector3 LEFT = new Vector3(-1.0, 0.0, 0.0);

    public static final Vector3 FORWARD = new Vector3(0.0, 0.0, 1.0);

    public static final Vector3 BACKWARD = new Vector3(0.0, 0.0, -1.0);

    public double x;

    public double y;

    public double z;

    public Vector3() {
        this(0.0, 0.0, 0.0);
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
     * 向量加法（返回新对象，不修改当前对象）
     */
    public Vector3 add(Vector3 other) {
        if (other == null) {
            return new Vector3(this.x, this.y, this.z);
        }
        return new Vector3(this.x + other.x, this.y + other.y, this.z + other.z);
    }

    /**
     * 向量减法（返回新对象，不修改当前对象）
     */
    public Vector3 subtract(Vector3 other) {
        if (other == null) {
            return new Vector3(this.x, this.y, this.z);
        }
        return new Vector3(this.x - other.x, this.y - other.y, this.z - other.z);
    }

    /**
     * 点积
     */
    public double dot(Vector3 other) {
        if (other == null) {
            return 0.0;
        }
        return this.x * other.x + this.y * other.y + this.z * other.z;
    }

    /**
     * 叉积
     */
    public Vector3 cross(Vector3 other) {
        if (other == null) {
            return new Vector3(0.0, 0.0, 0.0);
        }
        return new Vector3(
            this.y * other.z - this.z * other.y,
            this.z * other.x - this.x * other.z,
            this.x * other.y - this.y * other.x);
    }

    /**
     * 缩放向量（返回新对象，不修改当前对象）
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
     * 标准化（原地修改）
     */
    public void normalize() {
        double len = length();
        if (len > 0) {
            x /= len;
            y /= len;
            z /= len;
        }
    }

    /**
     * 计算与另一个向量的夹角（弧度）
     */
    public double angleTo(Vector3 other) {
        if (other == null) {
            return 0.0;
        }
        double len1 = length();
        double len2 = other.length();
        if (len1 <= 0.0 || len2 <= 0.0) {
            return 0.0;
        }

        double cos = dot(other) / (len1 * len2);
        cos = Math.max(-1.0, Math.min(1.0, cos));
        return Math.acos(cos);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Vector3 other)) {
            return false;
        }
        return Double.compare(this.x, other.x) == 0
            && Double.compare(this.y, other.y) == 0
            && Double.compare(this.z, other.z) == 0;
    }

    @Override
    public int hashCode() {
        int result = Double.hashCode(x);
        result = 31 * result + Double.hashCode(y);
        result = 31 * result + Double.hashCode(z);
        return result;
    }

    @Override
    public String toString() {
        return String.format("Vector3{x=%.2f, y=%.2f, z=%.2f}", x, y, z);
    }
}
