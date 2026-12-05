package com.gzc.just.play.last.war.sceneserver.sight.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.EventSink;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.ObjectSource;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.WatcherSource;
import com.gzc.just.play.last.war.sceneserver.sight.registry.DefaultSightRegistryCenter;

@DisplayName("CssSightSourceAdapter：新旧视野入口兼容桥")
class CssSightSourceAdapterTest {

    @Test
    @DisplayName("应优先走已注册的接口对象，并把未迁移对象回落到 legacy source/sink")
    void shouldPreferRegisteredSightContractsAndFallbackToLegacyDelegates() {
        BattleSession session = BattleSessions.create(1L, "sight-adapter-test");
        SightContext ctx = new SightContext(TestBundles.from(new TestCapabilitySource(session)),
            TestBundles.from(new TestCapabilitySource(session)), TestBundles.from(new TestCapabilitySource(session)),
                TestBundles.from(new TestCapabilitySource(session)), () -> 1234L);
        DefaultSightRegistryCenter registryCenter = new DefaultSightRegistryCenter();

        RecordingSightObject registeredObject = new RecordingSightObject(1001L, 12.5, 34.5);
        RecordingSightLight registeredLight = new RecordingSightLight(1002L, 20.0, 40.0, 88.0);
        registryCenter.registerObject(registeredObject);
        registryCenter.registerLight(registeredLight);

        List<Long> legacyAppears = new ArrayList<>();
        List<Long> legacyDisappears = new ArrayList<>();

        WatcherSource watcherSource = new WatcherSource() {
            @Override
            public Collection<Long> getWatcherGuids() {
                return List.of(3001L);
            }

            @Override
            public long getObserverObjGuid(long watcherGuid) {
                return 4001L;
            }

            @Override
            public double getSightRange(long watcherGuid) {
                return 50.0;
            }

            @Override
            public boolean isObWatcher(long watcherGuid) {
                return false;
            }

            @Override
            public CssSight getSight(long watcherGuid) {
                return null; // 返回 null，使用默认 sight
            }

            @Override
            public Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
                return java.util.Collections.emptySet();
            }

            @Override
            public boolean shouldSeedAllVisible(long watcherGuid) {
                return false;
            }
        };

        ObjectSource legacyObjectSource = new ObjectSource() {
            @Override
            public Collection<Long> getObjectGuids() {
                return List.of(2001L);
            }

            @Override
            public double getX(long objGuid) {
                return 91.0;
            }

            @Override
            public double getZ(long objGuid) {
                return 73.0;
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
            public boolean isInSightContainer(CssSight sight, long objGuid) {
                return objGuid == 2001L;
            }

            @Override
            public double getLightRange(long lightObjGuid) {
                return 66.0;
            }

            @Override
            public boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
                return objGuid == 2001L;
            }

            @Override
            public boolean isSensitive(long objGuid) {
                return objGuid == 2001L;
            }
        };

        EventSink legacySink = new EventSink() {
            @Override
            public void onAppear(long watcherGuid, List<Long> objGuids) {
                legacyAppears.addAll(objGuids);
            }

            @Override
            public void onDisappear(long watcherGuid, List<Long> objGuids) {
                legacyDisappears.addAll(objGuids);
            }
        };

        CssSightSourceAdapter adapter = new CssSightSourceAdapter(
            ctx,
            registryCenter,
            registryCenter,
            watcherSource,
            legacyObjectSource,
            legacySink);

        assertTrue(adapter.getObjectGuids().contains(1001L));
        assertTrue(adapter.getObjectGuids().contains(2001L));
        assertEquals(12.5, adapter.getX(1001L));
        assertEquals(34.5, adapter.getZ(1001L));
        assertEquals(20.0, adapter.getX(1002L));
        assertEquals(40.0, adapter.getZ(1002L));
        assertEquals(88.0, adapter.getLightRange(1002L));
        assertEquals(91.0, adapter.getX(2001L));
        assertEquals(73.0, adapter.getZ(2001L));
        CssSight testSight = new CssSight();
        assertTrue(adapter.isInSightContainer(testSight, 2001L));
        assertTrue(adapter.isAlwaysVisibleToWatcher(3001L, 2001L));
        assertTrue(adapter.isSensitive(2001L));

        adapter.onAppear(3001L, List.of(1001L, 2001L));
        adapter.onDisappear(3001L, List.of(1001L, 2001L));

        assertIterableEquals(List.of(3001L), registeredObject.appearWatchers);
        assertIterableEquals(List.of(3001L), registeredObject.disappearWatchers);
        assertIterableEquals(List.of(2001L), legacyAppears);
        assertIterableEquals(List.of(2001L), legacyDisappears);
        assertEquals(1234L, registeredObject.lastNowMillis);
    }

    private static final class RecordingSightObject implements ISSightObject {
        private final long guid;

        private final double x;

        private final double z;

        private final List<Long> appearWatchers = new ArrayList<>();

        private final List<Long> disappearWatchers = new ArrayList<>();

        private long lastNowMillis;

        private RecordingSightObject(long guid, double x, double z) {
            this.guid = guid;
            this.x = x;
            this.z = z;
        }

        @Override
        public long getSightGuid() {
            return guid;
        }

        @Override
        public double getSightX(SightContext ctx) {
            return x;
        }

        @Override
        public double getSightZ(SightContext ctx) {
            return z;
        }

        @Override
        public boolean isSightVisible(SightContext ctx) {
            return true;
        }

        @Override
        public boolean isInvisibleTo(long watcherGuid, SightContext ctx) {
            return false;
        }

        @Override
        public boolean isSensitive(SightContext ctx) {
            return true;
        }

        @Override
        public void onAppearInSight(long watcherGuid, SightContext ctx) {
            appearWatchers.add(watcherGuid);
            lastNowMillis = ctx.getNowMillis();
        }

        @Override
        public void onDisappearInSight(long watcherGuid, SightContext ctx) {
            disappearWatchers.add(watcherGuid);
            lastNowMillis = ctx.getNowMillis();
        }
    }

    private static final class RecordingSightLight implements ISSightLight {
        private final long guid;

        private final double x;

        private final double z;

        private final double range;

        private RecordingSightLight(long guid, double x, double z, double range) {
            this.guid = guid;
            this.x = x;
            this.z = z;
            this.range = range;
        }

        @Override
        public long getSightGuid() {
            return guid;
        }

        @Override
        public double getSightX(SightContext ctx) {
            return x;
        }

        @Override
        public double getSightZ(SightContext ctx) {
            return z;
        }

        @Override
        public double getLightDistance(SightContext ctx) {
            return range;
        }
    }
}
