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
}
