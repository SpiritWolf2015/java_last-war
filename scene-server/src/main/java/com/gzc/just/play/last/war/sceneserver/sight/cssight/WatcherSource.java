package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import java.util.Collection;
import java.util.Set;

/** WatcherSource（自 CssSightMgr 拆分出的顶层类型）。 */
public interface WatcherSource {
    Collection<Long> getWatcherGuids();

    /** watcher 的"观察实体"（通常是玩家英雄 objGuid）。 */
    long getObserverObjGuid(long watcherGuid);

    /** watcher 的视野半径。 */
    double getSightRange(long watcherGuid);

    /** 是否为 OB/上帝视角（全图可见）。 */
    boolean isObWatcher(long watcherGuid);

    /**
     * watcher 所在 sight（默认阶段统一返回 defaultSight）。
     * 对齐 C++：调用者直接持有 {@code CSSight*} 指针。
     */
    default CssSight getSight(long watcherGuid) {
        return null;
    }

    /**
     * 复用外部的"可见集合"存储（例如 BattleSession 原有的 playerVisibleObjGuids），用于兼容/平滑迁移。
     *
     * @param seedAllObjects 若需要全量 seed（见 {@link #shouldSeedAllVisible(long)}），则传入全量对象快照；否则为 null。
     */
    default Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
        return null;
    }

    /** 是否需要将可见集合初始化为"全量已出现"（用于兼容启动阶段先全量 GOAppear 再 Disappear 的链路）。 */
    default boolean shouldSeedAllVisible(long watcherGuid) {
        return true;
    }
}
