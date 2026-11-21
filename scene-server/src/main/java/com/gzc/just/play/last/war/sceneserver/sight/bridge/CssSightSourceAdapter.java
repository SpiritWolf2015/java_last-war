package com.gzc.just.play.last.war.sceneserver.sight.bridge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.EventSink;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.ObjectSource;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.WatcherSource;
import com.gzc.just.play.last.war.sceneserver.sight.registry.SightLightRegistry;
import com.gzc.just.play.last.war.sceneserver.sight.registry.SightObjectRegistry;

/**
 * 第一阶段兼容桥：把新 `ISSightLight` / `ISSightObject` registry 适配回旧 `CssSightMgr` 的
 * `WatcherSource + ObjectSource + EventSink` 三段式入口。
 * <p>
 * 设计目标：
 * - 对已注册的接口对象优先走新契约
 * - 对未迁移对象继续回落到旧 `SightSystem` 逻辑
 * - 在不改 `CssSightMgr` diff 算法的前提下，把对象建模入口先收口起来
 */
public final class CssSightSourceAdapter
    implements
        InBattleService,
        WatcherSource,
        ObjectSource,
        EventSink {

    private final SightContext ctx;

    private final SightObjectRegistry objectRegistry;

    private final SightLightRegistry lightRegistry;

    private final WatcherSource watcherSourceDelegate;

    private final ObjectSource legacyObjectSource;

    private final EventSink legacyEventSink;

    public CssSightSourceAdapter(SightContext ctx,
        SightObjectRegistry objectRegistry,
        SightLightRegistry lightRegistry,
        WatcherSource watcherSourceDelegate,
        ObjectSource legacyObjectSource,
        EventSink legacyEventSink) {
        this.ctx = Objects.requireNonNull(ctx, "ctx");
        this.objectRegistry = Objects.requireNonNull(objectRegistry, "objectRegistry");
        this.lightRegistry = Objects.requireNonNull(lightRegistry, "lightRegistry");
        this.watcherSourceDelegate = Objects.requireNonNull(watcherSourceDelegate, "watcherSourceDelegate");
        this.legacyObjectSource = Objects.requireNonNull(legacyObjectSource, "legacyObjectSource");
        this.legacyEventSink = Objects.requireNonNull(legacyEventSink, "legacyEventSink");
    }

    @Override
    public Collection<Long> getWatcherGuids() {
        return watcherSourceDelegate.getWatcherGuids();
    }

    @Override
    public long getObserverObjGuid(long watcherGuid) {
        return watcherSourceDelegate.getObserverObjGuid(watcherGuid);
    }

    @Override
    public double getSightRange(long watcherGuid) {
        return watcherSourceDelegate.getSightRange(watcherGuid);
    }

    @Override
    public boolean isObWatcher(long watcherGuid) {
        return watcherSourceDelegate.isObWatcher(watcherGuid);
    }

    @Override
    public CssSight getSight(long watcherGuid) {
        // TODO: 根据业务逻辑返回正确的 CssSight 引用
        return watcherSourceDelegate.getSight(watcherGuid);
    }

    @Override
    public Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
        return watcherSourceDelegate.getOrCreateVisibleSet(watcherGuid, seedAllObjects);
    }

    @Override
    public boolean shouldSeedAllVisible(long watcherGuid) {
        return watcherSourceDelegate.shouldSeedAllVisible(watcherGuid);
    }

    @Override
    public Collection<Long> getObjectGuids() {
        LinkedHashSet<Long> out = new LinkedHashSet<>();

        Collection<Long> legacyGuids = legacyObjectSource.getObjectGuids();
        if (legacyGuids != null && !legacyGuids.isEmpty()) {
            out.addAll(legacyGuids);
        }

        Collection<Long> registeredGuids = objectRegistry.snapshotObjectGuids();
        if (registeredGuids != null && !registeredGuids.isEmpty()) {
            out.addAll(registeredGuids);
        }

        return out.isEmpty() ? Collections.emptyList() : new ArrayList<>(out);
    }

    @Override
    public double getX(long objGuid) {
        ISSightObject sightObject = objectRegistry.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.getSightX(ctx);
        }
        ISSightLight sightLight = lightRegistry.getLight(objGuid);
        if (sightLight != null) {
            return sightLight.getSightX(ctx);
        }
        return legacyObjectSource.getX(objGuid);
    }

    @Override
    public double getZ(long objGuid) {
        ISSightObject sightObject = objectRegistry.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.getSightZ(ctx);
        }
        ISSightLight sightLight = lightRegistry.getLight(objGuid);
        if (sightLight != null) {
            return sightLight.getSightZ(ctx);
        }
        return legacyObjectSource.getZ(objGuid);
    }

    @Override
    public boolean isVisible(long objGuid) {
        ISSightObject sightObject = objectRegistry.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isSightVisible(ctx);
        }
        return legacyObjectSource.isVisible(objGuid);
    }

    @Override
    public boolean isInvisible(long watcherGuid, long objGuid) {
        ISSightObject sightObject = objectRegistry.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isInvisibleTo(watcherGuid, ctx);
        }
        return legacyObjectSource.isInvisible(watcherGuid, objGuid);
    }

    @Override
    public boolean isInSightContainer(CssSight sight, long objGuid) {
        ISSightObject sightObject = objectRegistry.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isInSightContainer(sight, ctx);
        }
        return legacyObjectSource.isInSightContainer(sight, objGuid);
    }

    @Override
    public double getLightRange(long lightObjGuid) {
        ISSightLight sightLight = lightRegistry.getLight(lightObjGuid);
        if (sightLight != null) {
            return sightLight.isLightActive(ctx) ? sightLight.getLightDistance(ctx) : 0.0;
        }
        return legacyObjectSource.getLightRange(lightObjGuid);
    }

    @Override
    public Collection<Long> getExtraLights(CssSight sight) {
        return legacyObjectSource.getExtraLights(sight);
    }

    @Override
    public boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
        ISSightObject sightObject = objectRegistry.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isAlwaysVisibleTo(watcherGuid, ctx);
        }
        return legacyObjectSource.isAlwaysVisibleToWatcher(watcherGuid, objGuid);
    }

    @Override
    public boolean isSensitive(long objGuid) {
        ISSightObject sightObject = objectRegistry.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isSensitive(ctx);
        }
        return legacyObjectSource.isSensitive(objGuid);
    }

    @Override
    public void onAppear(long watcherGuid, List<Long> objGuids) {
        dispatchObjectEvents(watcherGuid, objGuids, true);
    }

    @Override
    public void onDisappear(long watcherGuid, List<Long> objGuids) {
        dispatchObjectEvents(watcherGuid, objGuids, false);
    }

    private void dispatchObjectEvents(long watcherGuid, List<Long> objGuids, boolean appear) {
        if (objGuids == null || objGuids.isEmpty()) {
            return;
        }

        ArrayList<Long> legacyIds = new ArrayList<>();
        for (Long id : objGuids) {
            long objGuid = id != null ? id : 0L;
            if (objGuid <= 0) {
                continue;
            }
            ISSightObject sightObject = objectRegistry.getObject(objGuid);
            if (sightObject == null) {
                legacyIds.add(objGuid);
                continue;
            }
            if (appear) {
                sightObject.onAppearInSight(watcherGuid, ctx);
            } else {
                sightObject.onDisappearInSight(watcherGuid, ctx);
            }
        }

        if (legacyIds.isEmpty()) {
            return;
        }
        if (appear) {
            legacyEventSink.onAppear(watcherGuid, legacyIds);
        } else {
            legacyEventSink.onDisappear(watcherGuid, legacyIds);
        }
    }
}
