package com.gzc.just.play.last.war.sceneserver.sight.api;

/**
 * 视野光源契约：定义“谁提供视野、光源半径多大”。
 * <p>
 * 第一阶段先提供最小接口骨架，供 `CssSightSourceAdapter` 在兼容旧 `ObjectSource` 模式时优先读取。
 */
public interface ISSightLight {

    long getSightGuid();

    double getSightX(SightContext ctx);

    double getSightZ(SightContext ctx);

    double getLightDistance(SightContext ctx);

    default boolean isLightActive(SightContext ctx) {
        return true;
    }

    /**
     * 判断一个点是否在视野内（圆形判定）。
     * <p>
     * 对应 C++ {@code ISSightLight::IsInSight(float x, float y)}。
     *
     * @param x  目标点 X 坐标
     * @param y  目标点 Y 坐标（注意：C++ 用 Y，Java 用 Z，这里参数名保持 y 对应 C++ 的 y）
     * @param ctx 视野上下文
     * @return 是否在视野内（严格圆内，边界上返回 false）
     */
    default boolean isInSight(double x, double y, SightContext ctx) {
        double diffX = getSightX(ctx) - x;
        double diffY = getSightZ(ctx) - y;  // Java 用 Z 对应 C++ 的 Y
        double lightDist = getLightDistance(ctx);

        if (diffX > lightDist || diffX < -lightDist ||
                diffY > lightDist || diffY < -lightDist) {
            return false;
        }

        double rHoh = lightDist * lightDist;
        return diffX * diffX + diffY * diffY < rHoh;
    }
}
