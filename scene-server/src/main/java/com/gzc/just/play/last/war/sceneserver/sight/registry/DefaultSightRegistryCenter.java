package com.gzc.just.play.last.war.sceneserver.sight.registry;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.concurrent.ConcurrentHashMap;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;

/**
 * 第一阶段最小 registry 实现：统一管理 object/light 注册表。
 * <p>
 * 当前先承载基础骨架，后续 `GameUnitSightAdapter` / `RangeSightObject` 等对象接入时直接复用。
 */
public class DefaultSightRegistryCenter implements SightObjectRegistry, SightLightRegistry {

    private final ConcurrentHashMap<Long, ISSightObject> objects = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Long, ISSightLight> lights = new ConcurrentHashMap<>();

    @Override
    public void registerObject(ISSightObject sightObject) {
        if (sightObject == null || sightObject.getSightGuid() <= 0) {
            return;
        }
        objects.put(sightObject.getSightGuid(), sightObject);
    }

    @Override
    public void unregisterObject(long objGuid) {
        if (objGuid <= 0) {
            return;
        }
        objects.remove(objGuid);
    }

    @Override
    public ISSightObject getObject(long objGuid) {
        if (objGuid <= 0) {
            return null;
        }
        return objects.get(objGuid);
    }

    @Override
    public Collection<Long> snapshotObjectGuids() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(objects.keySet()));
    }

    @Override
    public void registerLight(ISSightLight sightLight) {
        if (sightLight == null || sightLight.getSightGuid() <= 0) {
            return;
        }
        lights.put(sightLight.getSightGuid(), sightLight);
    }

    @Override
    public void unregisterLight(long objGuid) {
        if (objGuid <= 0) {
            return;
        }
        lights.remove(objGuid);
    }

    @Override
    public ISSightLight getLight(long objGuid) {
        if (objGuid <= 0) {
            return null;
        }
        return lights.get(objGuid);
    }

    @Override
    public Collection<Long> snapshotLightGuids() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(lights.keySet()));
    }
}
