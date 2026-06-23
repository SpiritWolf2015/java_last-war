package com.gzc.just.play.last.war.sceneserver.battle.util;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

public final class BattleMath {

    private BattleMath() {
    }

    /**
     * 对齐 C++ {@code CSSBattle::SetDir}：
     * <pre>{@code
     *   toDir.set_angle(atan2f(dir.m_fZ, dir.m_fX) * 10000);
     * }</pre>
     * 返回 {@code atan2(z, x) * 10000}，整型存储，与客户端协议口径一致。
     *
     * @deprecated 协议角度请使用 {@link #calcAngleRadTimes10000(Vector3)}。
     *             此方法返回角度值（0–359），与 C++ SetDir 口径不符。
     */
    @Deprecated
    public static int calcAngleDeg(Vector3 dir) {
        if (dir == null) {
            return 0;
        }
        double dx = dir.getX();
        double dz = dir.getZ();
        if (Math.abs(dx) < 1e-6 && Math.abs(dz) < 1e-6) {
            return 0;
        }

        double deg = Math.toDegrees(Math.atan2(dz, dx));
        int angle = (int) Math.round(deg);
        angle %= 360;
        if (angle < 0) {
            angle += 360;
        }
        return angle;
    }

    /**
     * 对齐 C++ {@code CSSBattle::SetDir}：
     * <pre>{@code
     *   toDir.set_angle(atan2f(dir.m_fZ, dir.m_fX) * 10000);
     * }</pre>
     * 计算 {@code atan2(z, x) * 10000}，返回整型，直接填入 {@code GSToGC.Dir.angle}。
     *
     * <p>与 C++ 完全对齐：null 时返回 0；零向量时 atan2(0,0)=0。</p>
     */
    public static int calcAngleRadTimes10000(Vector3 dir) {
        if (dir == null) {
            return 0;
        }
        return (int) (Math.atan2(dir.getZ(), dir.getX()) * 10000);
    }

    // ==================== 形状/几何判定（对齐 C++ CSSBattle::IsInCircle/IsInRect/IsPointInCircularSector） ====================

    public static boolean isInCircle(double px, double pz, double ox, double oz, double radius) {
        if (radius <= 0) {
            return false;
        }
        double dx = px - ox;
        double dz = pz - oz;
        return dx * dx + dz * dz <= radius * radius;
    }

    /**
     * 对齐 C++ `CSSBattle::IsInRect`：前方矩形。
     * <p>
     * length：沿朝向的最大距离
     * width：到中心线的最大垂距（注意：不是全宽，而是半宽阈值）
     */
    public static boolean isInRect(double px, double pz,
                                  double cx, double cz,
                                  double length, double width,
                                  Vector3 dir) {
        if (length <= 0 || width <= 0) {
            return false;
        }
        Vector3 nd = normalizeXZ(dir);
        if (nd == null) {
            return false;
        }

        double fx = px - cx;
        double fz = pz - cz;
        double totLen = Math.sqrt(fx * fx + fz * fz);
        if (totLen <= 1e-9) {
            return true;
        }

        double dot = fx * nd.getX() + fz * nd.getZ();
        double angle = dot / totLen; // 因为 nd 已归一化，所以 denom=totLen
        if (angle < 0) {
            return false;
        }

        double curLength = totLen * angle;
        if (curLength > length) {
            return false;
        }

        double sin2 = 1.0 - angle * angle;
        if (sin2 < 0) {
            sin2 = 0;
        }
        double curWidth = totLen * Math.sqrt(sin2);
        return curWidth <= width;
    }

    /**
     * 对齐 C++ `CSSBattle::IsPointInCircularSector`：扇形。
     * <p>
     * theta：半角（弧度）
     */
    public static boolean isInCircularSector(double px, double pz,
                                             double ox, double oz,
                                             double theta,
                                             double radius,
                                             Vector3 dir) {
        if (radius <= 0) {
            return false;
        }
        Vector3 nd = normalizeXZ(dir);
        if (nd == null) {
            return false;
        }

        double dx = px - ox;
        double dz = pz - oz;
        double squareLength = dx * dx + dz * dz;
        if (squareLength > radius * radius) {
            return false;
        }

        double cosTheta = Math.cos(theta);
        double dotT = dx * nd.getX() + dz * nd.getZ();

        if (dotT >= 0 && cosTheta >= 0) {
            return dotT * dotT > squareLength * cosTheta * cosTheta;
        } else if (dotT < 0 && cosTheta < 0) {
            return dotT * dotT < squareLength * cosTheta * cosTheta;
        } else {
            return dotT >= 0;
        }
    }

    public static Vector3 normalizeXZ(Vector3 v) {
        if (v == null) {
            return null;
        }
        double x = v.getX();
        double z = v.getZ();
        double len = Math.sqrt(x * x + z * z);
        if (len <= 1e-9) {
            return null;
        }
        return new Vector3(x / len, 0, z / len);
    }

    // ==================== 数值/取整（对齐 C++ float->int 截断口径） ====================

    /**
     * 对齐 C++：float/double 转 int 时使用“向 0 截断”（不是四舍五入）。
     */
    public static int truncToInt(float v) {
        return (int) v;
    }

    /**
     * 对齐 C++：float/double 转 int 时使用“向 0 截断”（不是四舍五入）。
     */
    public static int truncToInt(double v) {
        return (int) v;
    }
}


