package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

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

        SightKey campKey = new SightKey(SightType.CAMP, /*group=*/1);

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
            public SightKey getSightKey(long wg) {
                return campKey;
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
            public Collection<Long> getExtraLights(SightKey sightKey) {
                if (campKey.equals(sightKey)) {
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

        mgr.tick(/*nowMillis=*/1000, /*fullUpdate=*/true, ws, os, sink);

        assertTrue(appeared.contains(enemyGuid), "enemy 应因 extra light 覆盖而出现");
    }
}
