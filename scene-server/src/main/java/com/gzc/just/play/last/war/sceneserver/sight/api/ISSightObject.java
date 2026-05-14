package com.gzc.just.play.last.war.sceneserver.sight.api;

import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;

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

    default boolean isInSightContainer(CssSight sight, SightContext ctx) {
        return false;
    }

    default boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        return false;
    }

    /**
     * 返回该对象所属的 SPECIAL 分组 ID。
     * 0 表示非专用 sight（对所有 watcher 可见），>0 表示仅对绑定了对应 specialGroup 的 watcher 可见。
     */
    default int getSpecialGroup() {
        return 0;
    }

    boolean isSensitive(SightContext ctx);

    void onAppearInSight(long watcherGuid, SightContext ctx);

    void onDisappearInSight(long watcherGuid, SightContext ctx);
}
