package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

@DisplayName("CssSightMgr：CAMP sight 额外 Light 语义")
class CssSightMgrExtraLightTest {

    @Test
    @DisplayName("extra light：即使 watcher 很远，也应能看到 light 覆盖范围内的对象")
    void extraLightShouldRevealObjectInCampSight() {
        CssSightMgr mgr = new CssSightMgr();

        long watcherGuid = 101L;
        long watcherHeroGuid = 1001L;

        long enemyGuid = 2001L;

        // 一个额外 light（例如 Range/场域），放在敌人附近。
        long extraLightGuid = Long.MAX_VALUE - 123;

        CssSight campSight = new CssSight();
        campSight.setCampSight(true);

        Set<Long> visible = new HashSet<>();
        List<Long> appeared = new ArrayList<>();

        CssSightMgr.WatcherSource ws = new CssSightMgr.WatcherSource() {
            @Override
            public Collection<Long> getWatcherGuids() {
                return Collections.singletonList(watcherGuid);
            }

            @Override
            public long getObserverObjGuid(long wg) {
                return watcherHeroGuid;
            }

            @Override
            public double getSightRange(long wg) {
                return 200.0;
            }

            @Override
            public boolean isObWatcher(long wg) {
                return false;
            }

            @Override
            public CssSight getSight(long wg) {
                return campSight;
            }

            @Override
            public Set<Long> getOrCreateVisibleSet(long wg, Collection<Long> seedAllObjects) {
                return visible;
            }

            @Override
            public boolean shouldSeedAllVisible(long wg) {
                return false;
            }
        };

        CssSightMgr.ObjectSource os = new CssSightMgr.ObjectSource() {
            @Override
            public Collection<Long> getObjectGuids() {
                ArrayList<Long> all = new ArrayList<>();
                all.add(watcherHeroGuid);
                all.add(enemyGuid);
                all.add(extraLightGuid);
                return all;
            }

            @Override
            public double getX(long objGuid) {
                if (objGuid == watcherHeroGuid) {
                    return 0.0;
                }
                if (objGuid == enemyGuid) {
                    return 10_000.0;
                }
                if (objGuid == extraLightGuid) {
                    return 10_000.0;
                }
                return 0.0;
            }

            @Override
            public double getZ(long objGuid) {
                return 0.0;
            }

            @Override
            public boolean isVisible(long objGuid) {
                return true;
            }

            @Override
            public boolean isInvisible(long watcherGuid, long objGuid) {
                return false;
            }

            @Override
            public double getLightRange(long lightObjGuid) {
                if (lightObjGuid == watcherHeroGuid) {
                    return 200.0;
                }
                if (lightObjGuid == extraLightGuid) {
                    return 200.0;
                }
                return 0.0;
            }

            @Override
            public Collection<Long> getExtraLights(CssSight sight) {
                if (sight != null && sight.isCampSight()) {
                    return Collections.singletonList(extraLightGuid);
                }
                return Collections.emptyList();
            }

            @Override
            public boolean isSensitive(long objGuid) {
                return false;
            }
        };

        CssSightMgr.EventSink sink = new CssSightMgr.EventSink() {
            @Override
            public void onAppear(long wg, List<Long> objGuids) {
                if (wg == watcherGuid && objGuids != null) {
                    appeared.addAll(objGuids);
                }
            }

            @Override
            public void onDisappear(long wg, List<Long> objGuids) {
            }
        };

        mgr.tick(/*nowMillis=*/1000, /*fullUpdate=*/true, ws, os, sink, new SightContext(null, () -> 1000L));

        assertTrue(appeared.contains(enemyGuid), "enemy 应因 extra light 覆盖而出现");
    }

    @Test
    @DisplayName("同一对象最多只允许占用 3 个 sight 容器，第 4 个应被拒绝")
    void objectShouldRejectFourthSightContainer() {
        CssSightMgr mgr = new CssSightMgr();

        long objectGuid = 9001L;
        long observer1 = 1001L;
        long observer2 = 1002L;
        long observer3 = 1003L;
        long observer4 = 1004L;

        Map<Long, Long> watcherToObserver = new HashMap<>();
        watcherToObserver.put(1L, observer1);
        watcherToObserver.put(2L, observer2);
        watcherToObserver.put(3L, observer3);
        watcherToObserver.put(4L, observer4);

        Map<Long, CssSight> watcherToSight = new HashMap<>();
        CssSight campSight1 = new CssSight();
        campSight1.setCampSight(true);
        CssSight campSight2 = new CssSight();
        campSight2.setCampSight(true);
        CssSight defaultSight = new CssSight();
        CssSight specialSight = new CssSight();
        specialSight.setSpecialGroup(9);
        watcherToSight.put(1L, campSight1);
        watcherToSight.put(2L, campSight2);
        watcherToSight.put(3L, defaultSight);
        watcherToSight.put(4L, specialSight);

        Map<Long, Set<Long>> visibleByWatcher = new HashMap<>();
        Map<Long, List<Long>> appearedByWatcher = new HashMap<>();

        CssSightMgr.WatcherSource ws = new CssSightMgr.WatcherSource() {
            @Override
            public Collection<Long> getWatcherGuids() {
                return List.of(1L, 2L, 3L, 4L);
            }

            @Override
            public long getObserverObjGuid(long watcherGuid) {
                return watcherToObserver.getOrDefault(watcherGuid, 0L);
            }

            @Override
            public double getSightRange(long watcherGuid) {
                return 200.0;
            }

            @Override
            public boolean isObWatcher(long watcherGuid) {
                return false;
            }

            @Override
            public CssSight getSight(long watcherGuid) {
                return watcherToSight.get(watcherGuid);
            }

            @Override
            public Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
                return visibleByWatcher.computeIfAbsent(watcherGuid, k -> new HashSet<>());
            }

            @Override
            public boolean shouldSeedAllVisible(long watcherGuid) {
                return false;
            }
        };

        CssSightMgr.ObjectSource os = new CssSightMgr.ObjectSource() {
            @Override
            public Collection<Long> getObjectGuids() {
                return List.of(observer1, observer2, observer3, observer4, objectGuid);
            }

            @Override
            public double getX(long objGuid) {
                return (objGuid == objectGuid) ? 10.0 : 0.0;
            }

            @Override
            public double getZ(long objGuid) {
                return 0.0;
            }

            @Override
            public boolean isVisible(long objGuid) {
                return true;
            }

            @Override
            public boolean isInvisible(long watcherGuid, long objGuid) {
                return false;
            }

            @Override
            public double getLightRange(long lightObjGuid) {
                if (lightObjGuid == observer1 || lightObjGuid == observer2 || lightObjGuid == observer3
                    || lightObjGuid == observer4) {
                    return 200.0;
                }
                return 0.0;
            }

            @Override
            public boolean isSensitive(long objGuid) {
                return false;
            }
        };

        CssSightMgr.EventSink sink = new CssSightMgr.EventSink() {
            @Override
            public void onAppear(long watcherGuid, List<Long> objGuids) {
                appearedByWatcher.computeIfAbsent(watcherGuid, k -> new ArrayList<>()).addAll(objGuids);
            }

            @Override
            public void onDisappear(long watcherGuid, List<Long> objGuids) {
            }
        };

        mgr.tick(1000, true, ws, os, sink, new SightContext(null, () -> 1000L));

        assertTrue(appearedByWatcher.getOrDefault(1L, List.of()).contains(objectGuid),
            "watcher1 应先占用第 1 个 sight 槽位，当前 appeared=" + appearedByWatcher + ", tracked="
                + mgr.getTrackedSightsForObject(objectGuid));
        assertTrue(appearedByWatcher.getOrDefault(2L, List.of()).contains(objectGuid),
            "watcher2 应先占用第 2 个 sight 槽位，当前 appeared=" + appearedByWatcher + ", tracked="
                + mgr.getTrackedSightsForObject(objectGuid));
        assertTrue(appearedByWatcher.getOrDefault(3L, List.of()).contains(objectGuid),
            "watcher3 应先占用第 3 个 sight 槽位，当前 appeared=" + appearedByWatcher + ", tracked="
                + mgr.getTrackedSightsForObject(objectGuid));
        assertFalse(appearedByWatcher.getOrDefault(4L, List.of()).contains(objectGuid),
            "第 4 个 sight 容器应被拒绝，当前 appeared=" + appearedByWatcher + ", tracked="
                + mgr.getTrackedSightsForObject(objectGuid));
        assertEquals(3, mgr.getTrackedSightsForObject(objectGuid).size(),
            "对象最多只能记录 3 个 sight 槽位，当前 tracked=" + mgr.getTrackedSightsForObject(objectGuid));
        assertFalse(mgr.getWatchersForObject(objectGuid).contains(4L),
            "第 4 个 sight 的 watcher 不应进入对象反向索引，当前 watchers=" + mgr.getWatchersForObject(objectGuid));
    }
}
