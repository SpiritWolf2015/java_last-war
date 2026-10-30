package com.gzc.just.play.last.war.sceneserver.sight.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

@DisplayName("DefaultSightRegistryCenter：第一阶段 registry 骨架")
class DefaultSightRegistryCenterTest {

    @Test
    @DisplayName("应维护 sight object 与 sight light 的注册、查询和快照")
    void shouldManageSightObjectAndLightRegistrations() {
        DefaultSightRegistryCenter registryCenter = new DefaultSightRegistryCenter();
        DummySightObject sightObject = new DummySightObject(1001L);
        DummySightLight sightLight = new DummySightLight(2001L);

        registryCenter.registerObject(sightObject);
        registryCenter.registerLight(sightLight);

        assertEquals(sightObject, registryCenter.getObject(1001L));
        assertEquals(sightLight, registryCenter.getLight(2001L));
        assertTrue(registryCenter.snapshotObjectGuids().contains(1001L));
        assertTrue(registryCenter.snapshotLightGuids().contains(2001L));

        registryCenter.unregisterObject(1001L);
        registryCenter.unregisterLight(2001L);

        assertNull(registryCenter.getObject(1001L));
        assertNull(registryCenter.getLight(2001L));
        assertTrue(registryCenter.snapshotObjectGuids().isEmpty());
        assertTrue(registryCenter.snapshotLightGuids().isEmpty());
    }

    private static final class DummySightObject implements ISSightObject {
        private final long guid;

        private DummySightObject(long guid) {
            this.guid = guid;
        }

        @Override
        public long getSightGuid() {
            return guid;
        }

        @Override
        public double getSightX(SightContext ctx) {
            return 0;
        }

        @Override
        public double getSightZ(SightContext ctx) {
            return 0;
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
            return false;
        }

        @Override
        public void onAppearInSight(long watcherGuid, SightContext ctx) {
        }

        @Override
        public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        }
    }

    private static final class DummySightLight implements ISSightLight {
        private final long guid;

        private DummySightLight(long guid) {
            this.guid = guid;
        }

        @Override
        public long getSightGuid() {
            return guid;
        }

        @Override
        public double getSightX(SightContext ctx) {
            return 0;
        }

        @Override
        public double getSightZ(SightContext ctx) {
            return 0;
        }

        @Override
        public double getLightDistance(SightContext ctx) {
            return 0;
        }
    }
}
