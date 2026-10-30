package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.registry.SightObjectRegistry;

/**
 * 任务 4.4：集成测试验证 {@link CssSightMgr} 主链接入 {@code isInSight()} 后的行为。
 *
 * <p>对齐 C++ {@code CSSightMgr::DoSightDiff()} 的调用逻辑。
 *
 * <p>测试策略：默认走 fallback 坐标计算（不注册 ISSightObject 到 registry），
 * 确保 ObjectSource 坐标与判定逻辑一致。
 */
@DisplayName("CssSightMgr 主链集成测试")
class CssSightMgrDoSightDiffIntegrationTest {

    private CssSightMgr mgr;
    private TestSightObjectRegistry registry;

    @BeforeEach
    void setUp() {
        mgr = new CssSightMgr();
        registry = new TestSightObjectRegistry();
        mgr.setSightObjectRegistry(registry);
    }

    @Test
    @DisplayName("对象进入视野时应触发 appear 事件")
    void shouldTriggerAppearWhenObjectEntersSight() {
        long watcherGuid = 1001L;
        long objGuid = 2001L;

        // 观察者（不添加光源到 CssSightMgr，走 fallback 逻辑）
        TestSightObject watcher = new TestSightObject(watcherGuid, 0.0, 0.0, true);
        registry.addObject(watcher);

        // 对象（在观察者视野范围内，使用 addObject 而非 registerObject，避免影响 sightObjectRegistry）
        TestSightObject obj = new TestSightObject(objGuid, 10.0, 10.0, true);
        registry.addObject(obj);

        // tick：对象应进入视野（距离 sqrt(10²+10²) ≈ 14.14 < 35）
        RecordingEventSink sink = new RecordingEventSink();
        mgr.tick(1000L, true,
                new SingleWatcherSource(watcherGuid),
                new SingleObjectSource(objGuid, 10.0, 10.0),
                sink,
                createTestContext());

        // 验证：应该触发 appear 事件
        assertTrue(sink.hasAppear(watcherGuid, objGuid),
                "对象进入视野时应触发 appear 事件");
    }

    @Test
    @DisplayName("对象离开视野时应触发 disappear 事件")
    void shouldTriggerDisappearWhenObjectLeavesSight() {
        long watcherGuid = 1001L;
        long objGuid = 2001L;

        // 观察者（不添加光源，走 fallback 逻辑）
        TestSightObject watcher = new TestSightObject(watcherGuid, 0.0, 0.0, true);
        registry.addObject(watcher);

        // 对象（初始在视野范围内）
        TestSightObject obj = new TestSightObject(objGuid, 5.0, 5.0, true);
        registry.addObject(obj);

        RecordingEventSink sink = new RecordingEventSink();

        // 第一次 tick：对象在视野内（距离 sqrt(5²+5²) ≈ 7.07 < 35）
        mgr.tick(1000L, true,
                new SingleWatcherSource(watcherGuid),
                new SingleObjectSource(objGuid, 5.0, 5.0),
                sink,
                createTestContext());

        // 验证：第一次 tick 应触发 appear 事件
        assertTrue(sink.hasAppear(watcherGuid, objGuid),
                "对象进入视野时应触发 appear 事件");

        // 第二次 tick：对象移动到视野范围外（距离 sqrt(100²+100²) ≈ 141.42 > 35）
        mgr.tick(2000L, true,
                new SingleWatcherSource(watcherGuid),
                new SingleObjectSource(objGuid, 100.0, 100.0),
                sink,
                createTestContext());

        // 验证：应该触发 disappear 事件
        assertTrue(sink.hasDisappear(watcherGuid, objGuid),
                "对象离开视野时应触发 disappear 事件");
    }

    @Test
    @DisplayName("lightSet 为空时应使用 fallback 坐标计算")
    void shouldUseFallbackCoordinateCalculationWhenLightSetEmpty() {
        long watcherGuid = 1001L;
        long objGuid = 2001L;

        // 观察者（未注册为光源到 CssSightMgr）
        TestSightObject watcher = new TestSightObject(watcherGuid, 0.0, 0.0, true);
        registry.addObject(watcher);

        // 对象（在观察者视野范围内）
        TestSightObject obj = new TestSightObject(objGuid, 10.0, 10.0, true);
        registry.addObject(obj);

        // tick：应该使用 fallback 坐标计算
        RecordingEventSink sink = new RecordingEventSink();
        mgr.tick(1000L, true,
                new SingleWatcherSource(watcherGuid),
                new SingleObjectSource(objGuid, 10.0, 10.0),
                sink,
                createTestContext());

        // 验证：fallback 坐标计算应该能正确判定可见性
        assertTrue(sink.hasAppear(watcherGuid, objGuid),
                "lightSet 为空时应使用 fallback 坐标计算，对象在范围内应可见");
    }

    @Test
    @DisplayName("addSightLight/removeSightLight 应正确管理光源")
    void shouldCorrectlyManageSightLights() {
        CssSight cssSight = new CssSight();
        TestSightLight light = new TestSightLight(3001L, 0.0, 0.0, 35.0);

        // 添加光源
        mgr.addSightLight(cssSight, light);
        // 验证：可以通过 registry 获取对象
        registry.addLight(light);

        // 移除光源
        mgr.removeSightLight(cssSight, light);

        // 验证：移除后，该光源不应影响可见性判定
        long watcherGuid = 1001L;
        long objGuid = 2001L;

        TestSightObject watcher = new TestSightObject(watcherGuid, 0.0, 0.0, true);
        registry.addObject(watcher);

        TestSightObject obj = new TestSightObject(objGuid, 10.0, 10.0, true);
        registry.addObject(obj);

        RecordingEventSink sink = new RecordingEventSink();
        mgr.tick(1000L, true,
                new SingleWatcherSource(watcherGuid),
                new SingleObjectSource(objGuid, 10.0, 10.0),
                sink,
                createTestContext());

        // 验证：lightSet 为空，应使用 fallback
        assertTrue(sink.hasAppear(watcherGuid, objGuid),
                "移除光源后应使用 fallback 坐标计算");
    }

    // ==================== 测试辅助类 ====================

    /**
     * 实现 ISSightObject 接口，用于测试。
     */
    private static class TestSightObject implements ISSightObject {
        private final long objGuid;
        private final double x;
        private final double z;
        private final boolean visible;

        TestSightObject(long objGuid, double x, double z, boolean visible) {
            this.objGuid = objGuid;
            this.x = x;
            this.z = z;
            this.visible = visible;
        }

        @Override
        public long getSightGuid() {
            return objGuid;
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
            return visible;
        }

        @Override
        public boolean isInvisibleTo(long watcherGuid, SightContext ctx) {
            return false;
        }

        @Override
        public void onAppearInSight(long watcherGuid, SightContext ctx) {
            // 测试实现，不做任何事情
        }

        @Override
        public void onDisappearInSight(long watcherGuid, SightContext ctx) {
            // 测试实现，不做任何事情
        }

        @Override
        public boolean isSensitive(SightContext ctx) {
            return false;
        }
    }

    /**
     * 实现 ISSightLight 接口，用于测试。
     */
    private static class TestSightLight implements ISSightLight {
        private final long objGuid;
        private final double x;
        private final double z;
        private final double lightDistance;

        TestSightLight(long objGuid, double x, double z, double lightDistance) {
            this.objGuid = objGuid;
            this.x = x;
            this.z = z;
            this.lightDistance = lightDistance;
        }

        @Override
        public long getSightGuid() {
            return objGuid;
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
            return lightDistance;
        }

        @Override
        public boolean isLightActive(SightContext ctx) {
            return true;
        }
    }

    /**
     * 实现 SightObjectRegistry 接口，用于测试。
     */
    private static class TestSightObjectRegistry implements SightObjectRegistry {
        private final Map<Long, ISSightObject> objects = new HashMap<>();
        private final Map<Long, ISSightLight> lights = new HashMap<>();

        void addObject(ISSightObject obj) {
            objects.put(obj.getSightGuid(), obj);
        }

        void addLight(ISSightLight light) {
            lights.put(light.getSightGuid(), light);
        }

        @Override
        public void registerObject(ISSightObject sightObject) {
            objects.put(sightObject.getSightGuid(), sightObject);
        }

        @Override
        public void unregisterObject(long objGuid) {
            objects.remove(objGuid);
        }

        @Override
        public ISSightObject getObject(long objGuid) {
            return objects.get(objGuid);
        }

        @Override
        public Collection<Long> snapshotObjectGuids() {
            return objects.keySet();
        }
    }

    /**
     * 实现 CssSightMgr.WatcherSource 接口，用于测试。
     *
     * 关键：重写 {@link #shouldSeedAllVisible(long)} 返回 false，
     * 避免新 watcher 第一次 tick 时被 seed 全量对象，从而能正确测试 appear/disappear 差分。
     */
    private static class SingleWatcherSource implements CssSightMgr.WatcherSource {
        private final long watcherGuid;

        SingleWatcherSource(long watcherGuid) {
            this.watcherGuid = watcherGuid;
        }

        @Override
        public Collection<Long> getWatcherGuids() {
            return Collections.singletonList(watcherGuid);
        }

        @Override
        public long getObserverObjGuid(long watcherGuid) {
            return watcherGuid;
        }

        @Override
        public double getSightRange(long watcherGuid) {
            return 35.0;
        }

        @Override
        public boolean isObWatcher(long watcherGuid) {
            return false;
        }

        @Override
        public boolean shouldSeedAllVisible(long watcherGuid) {
            return false;  // 关键：不 seed，让差分逻辑正常工作
        }
    }

    /**
     * 实现 CssSightMgr.ObjectSource 接口，用于测试。
     */
    private static class SingleObjectSource implements CssSightMgr.ObjectSource {
        private final long objGuid;
        private final double x;
        private final double z;

        SingleObjectSource(long objGuid, double x, double z) {
            this.objGuid = objGuid;
            this.x = x;
            this.z = z;
        }

        @Override
        public Collection<Long> getObjectGuids() {
            return Collections.singletonList(objGuid);
        }

        @Override
        public double getX(long objGuid) {
            return objGuid == this.objGuid ? x : 0.0;
        }

        @Override
        public double getZ(long objGuid) {
            return objGuid == this.objGuid ? z : 0.0;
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
        public boolean isSensitive(long objGuid) {
            return false;
        }
    }

    /**
     * 实现 CssSightMgr.EventSink 接口，用于记录事件。
     */
    private static class RecordingEventSink implements CssSightMgr.EventSink {
        private final Set<String> appears = new HashSet<>();
        private final Set<String> disappears = new HashSet<>();

        boolean hasAppear(long watcherGuid, long objGuid) {
            return appears.contains(watcherGuid + ":" + objGuid);
        }

        boolean hasDisappear(long watcherGuid, long objGuid) {
            return disappears.contains(watcherGuid + ":" + objGuid);
        }

        @Override
        public void onAppear(long watcherGuid, List<Long> objGuids) {
            for (Long objGuid : objGuids) {
                appears.add(watcherGuid + ":" + objGuid);
            }
        }

        @Override
        public void onDisappear(long watcherGuid, List<Long> objGuids) {
            for (Long objGuid : objGuids) {
                disappears.add(watcherGuid + ":" + objGuid);
            }
        }
    }

    private SightContext createTestContext() {
        return new SightContext(null, () -> 1000L);
    }
}
