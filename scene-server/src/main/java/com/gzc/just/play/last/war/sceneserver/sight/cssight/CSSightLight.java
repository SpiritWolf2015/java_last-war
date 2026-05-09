package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

/**
 * 视野光源包装器（对应 C++ {@code CSSightLight}）。
 * <p>
 * 持有 {@link ISSightLight} 引用，提供视野判定能力。
 * 对应 C++ 的 {@code ISSightLight* m_iterface} 包装模式。
 */
public class CSSightLight {

    /**
     * 被包装的视野光源（对应 C++ {@code ISSightLight* m_iterface}）。
     */
    private ISSightLight light;

    /**
     * 设置被包装的视野光源（对应 C++ {@code SetLightInterface}）。
     *
     * @param light 视野光源接口实例
     */
    public void setLightInterface(ISSightLight light) {
        this.light = light;
    }

    /**
     * 清空被包装的引用（对应 C++ {@code Clear}）。
     */
    public void clear() {
        this.light = null;
    }

    /**
     * 判断一个点是否在视野内（圆形判定）。
     * <p>
     * 对应 C++ {@code IsInSight(float x, float y)}。
     * <p>
     * 委托给被包装的 {@link ISSightLight} 引用获取光源坐标和视野半径，
     * 然后使用圆形判定逻辑返回结果。
     *
     * @param x  目标点 X 坐标
     * @param y  目标点 Y 坐标
     * @param ctx 视野上下文
     * @return 是否在视野内（严格圆内，边界上返回 false）
     * @throws IllegalStateException 如果 {@code light} 为 {@code null}
     */
    public boolean isInSight(double x, double y, SightContext ctx) {
        if (light == null) {
            throw new IllegalStateException("ISSightLight reference is null. Call setLightInterface() first.");
        }

        double diffX = light.getSightX(ctx) - x;
        double diffY = light.getSightZ(ctx) - y;  // Java 用 Z 对应 C++ 的 Y
        double lightDist = light.getLightDistance(ctx);

        if (diffX > lightDist || diffX < -lightDist ||
                diffY > lightDist || diffY < -lightDist) {
            return false;
        }

        double rHoh = lightDist * lightDist;
        return diffX * diffX + diffY * diffY < rHoh;
    }

    /**
     * 获取被包装的视野光源。
     *
     * @return 视野光源接口实例，可能为 {@code null}
     */
    public ISSightLight getLight() {
        return light;
    }
}
