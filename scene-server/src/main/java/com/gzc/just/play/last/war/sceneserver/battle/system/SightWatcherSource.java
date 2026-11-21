package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.WatcherSource;

/** SightWatcherSource：由 SightSystem 拆出的顶层 WatcherSource 实现。 */
public class SightWatcherSource implements WatcherSource {

    private final SightSystem owner;

    public SightWatcherSource(SightSystem owner) {
        this.owner = owner;
    }

    @Override
    public Collection<Long> getWatcherGuids() {
        return new ArrayList<>(owner.currentWatcherGuids);
    }

    @Override
    public long getObserverObjGuid(long watcherGuid) {
        Long hero = owner.currentPlayerToHeroObjGuid.get(watcherGuid);
        return hero != null ? hero : 0L;
    }

    @Override
    public double getSightRange(long watcherGuid) {
        long heroObjGuid = getObserverObjGuid(watcherGuid);
        GameUnit observer = owner.currentUnits.get(heroObjGuid);
        return owner.getSightRange(observer);
    }

    @Override
    public boolean isObWatcher(long watcherGuid) {
        return owner.playerView.isPlayerObserver(watcherGuid);
    }

    @Override
    public CssSight getSight(long watcherGuid) {
        if (isObWatcher(watcherGuid)) {
            return owner.obSight;
        }
        CssSight override = owner.watcherSightOverrides.get(watcherGuid);
        if (override != null) {
            return override;
        }
        long heroObjGuid = getObserverObjGuid(watcherGuid);
        GameUnit observer = owner.currentUnits.get(heroObjGuid);
        GameObjectCamp camp = observer != null ? observer.getCamp() : null;
        if (camp != null && camp != GameObjectCamp.ALL_PEACE) {
            Integer campCode = camp.getCode();
            CssSight campSight = owner.campToSight.get(campCode);
            if (campSight == null) {
                campSight = new CssSight();
                campSight.setCampSight(true);
                campSight.setCamp(camp);
                owner.campToSight.put(campCode, campSight);
            }
            return campSight;
        }
        return new CssSight();
    }

    @Override
    public Set<Long> getOrCreateVisibleSet(long watcherGuid, Collection<Long> seedAllObjects) {
        if (watcherGuid <= 0) {
            return null;
        }
        Set<Long> visible = owner.playerVisibleObjGuids.get(watcherGuid);
        if (visible == null) {
            if (seedAllObjects != null && !seedAllObjects.isEmpty()) {
                visible = new HashSet<>(seedAllObjects);
            } else {
                visible = new HashSet<>();
            }
            owner.playerVisibleObjGuids.put(watcherGuid, visible);
        }
        return visible;
    }

    @Override
    public boolean shouldSeedAllVisible(long watcherGuid) {
        return false;
    }
}
