package com.gzc.just.play.last.war.common.model;

/**
 * 位置信息
 */
public class Position {

    /**
     * X 坐标
     */
    private double x;

    /**
     * Y 坐标
     */
    private double y;

    /**
     * Z 坐标
     */
    private double z;

    /**
     * 默认构造方法
     */
    public Position() {
        this.x = 0.0;
        this.y = 0.0;
        this.z = 0.0;
    }

    /**
     * 使用 x、y、z 坐标构造
     */
    public Position(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /**
     * 使用 x、y 坐标构造（z 默认为 0）
     */
    public Position(double x, double y) {
        this.x = x;
        this.y = y;
        this.z = 0.0;
    }

    /**
     * 计算到另一个位置的距离
     */
    public double distanceTo(Position other) {
        double dx = this.x - other.x;
        double dy = this.y - other.y;
        double dz = this.z - other.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * 判断是否在指定距离内
     */
    public boolean isWithinDistance(Position other, double distance) {
        return distanceTo(other) <= distance;
    }

    /**
     * 获取方向（字符串形式）
     */
    public String getDirection() {
        // 计算主方向
        if (Math.abs(x) > Math.abs(y)) {
            return x > 0 ? "East" : "West";
        } else {
            return y > 0 ? "North" : "South";
        }
    }

    // Getter 与 Setter 方法
    public double getX() {
        return x;
    }

    public void setX(double x) {
        this.x = x;
    }

    public double getY() {
        return y;
    }

    public void setY(double y) {
        this.y = y;
    }

    public double getZ() {
        return z;
    }

    public void setZ(double z) {
        this.z = z;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        Position position = (Position) o;

        if (Double.compare(position.x, x) != 0) {
            return false;
        }
        if (Double.compare(position.y, y) != 0) {
            return false;
        }
        return Double.compare(position.z, z) == 0;
    }

    @Override
    public int hashCode() {
        long xBits = Double.doubleToLongBits(x);
        long yBits = Double.doubleToLongBits(y);
        long zBits = Double.doubleToLongBits(z);

        int result = (int) (xBits ^ (xBits >>> 32));
        result = 31 * result + (int) (yBits ^ (yBits >>> 32));
        result = 31 * result + (int) (zBits ^ (zBits >>> 32));
        return result;
    }

    @Override
    public String toString() {
        return String.format("(%.2f, %.2f, %.2f)", x, y, z);
    }
}
