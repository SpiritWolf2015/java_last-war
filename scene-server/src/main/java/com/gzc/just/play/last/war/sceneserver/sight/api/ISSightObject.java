package com.gzc.just.play.last.war.sceneserver.sight.api;

import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey;

/**
 * 被观察对象契约：定义“谁被看见、何时出现/消失、是否对 watcher 隐身”。
 * <p>
 * 第一阶段先保持最小接口面，后续再把 `Range/Link/Virtual/GameUnit` 逐步迁入该契约。
 */
public interface ISSightObject {

    long getSightGuid();

    double getSightX(SightContext ctx);

    double getSightZ(SightContext ctx);

    boolean isSightVisible(SightContext ctx);

    boolean isInvisibleTo(long watcherGuid, SightContext ctx);

    default boolean isInSightContainer(SightKey sightKey, SightContext ctx) {
        return false;
    }

    default boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        return false;
    }

    boolean isSensitive(SightContext ctx);

    void onAppearInSight(long watcherGuid, SightContext ctx);

    void onDisappearInSight(long watcherGuid, SightContext ctx);
}
