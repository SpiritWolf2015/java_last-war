package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.ObjectSource;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;

/** SightObjectSource：由 SightSystem 拆出的顶层 ObjectSource 实现。 */
public class SightObjectSource implements ObjectSource {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final SightSystem owner;

    public SightObjectSource(SightSystem owner) {
        this.owner = owner;
    }

    @Override
    public Collection<Long> getObjectGuids() {
        return new ArrayList<>(owner.currentObjectGuids);
    }

    @Override
    public double getX(long objGuid) {
        GameUnit u = owner.currentUnits.get(objGuid);
        if (u != null) {
            return u.getPosX();
        }
        ISSightObject sightObject = owner.sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.getSightX(owner.sightContext);
        }
        return 0.0;
    }

    @Override
    public double getZ(long objGuid) {
        GameUnit u = owner.currentUnits.get(objGuid);
        if (u != null) {
            return u.getPosZ();
        }
        ISSightObject sightObject = owner.sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.getSightZ(owner.sightContext);
        }
        return 0.0;
    }

    @Override
    public boolean isVisible(long objGuid) {
        GameUnit u = owner.currentUnits.get(objGuid);
        if (u != null) {
            return u.isVisible();
        }
        ISSightObject sightObject = owner.sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isSightVisible(owner.sightContext);
        }
        return false;
    }

    @Override
    public boolean isInvisible(long watcherGuid, long objGuid) {
        ISSightObject sightObject = owner.sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isInvisibleTo(watcherGuid, owner.sightContext);
        }
        return true;
    }

    @Override
    public boolean isInSightContainer(CssSight sight, long objGuid) {
        ISSightObject sightObject = owner.sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isInSightContainer(sight, owner.sightContext);
        }
        return false;
    }

    @Override
    public double getLightRange(long lightObjGuid) {
        GameUnit u = owner.currentUnits.get(lightObjGuid);
        if (u != null) {
            if (u.isDead() || !u.isVisible()) {
                return 0.0;
            }
            return owner.getSightRange(u);
        }
        ISSightLight lightObject = owner.sightRegistryCenter.getLight(lightObjGuid);
        if (lightObject != null && lightObject instanceof RangeSightObject) {
            return ((RangeSightObject) lightObject).getLightDistance(owner.sightContext);
        }
        return 0.0;
    }

    @Override
    public Collection<Long> getExtraLights(CssSight sight) {
        if (sight == null) {
            return Collections.emptyList();
        }
        Set<Long> result = new HashSet<>();
        for (ISSightLight light : sight.getLightSet()) {
            if (light != null) {
                result.add(light.getSightGuid());
            }
        }
        return result;
    }

    @Override
    public boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
        if (watcherGuid <= 0 || objGuid <= 0) {
            return false;
        }
        Long heroObjGuid = owner.currentPlayerToHeroObjGuid.get(watcherGuid);
        long observerObjGuid = (heroObjGuid != null) ? heroObjGuid : 0L;
        if (observerObjGuid <= 0) {
            return false;
        }
        ISSightObject sightObject = owner.sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isAlwaysVisibleTo(watcherGuid, owner.sightContext);
        }
        GameUnit target = owner.currentUnits.get(objGuid);
        if (target != null) {
            return target.getMasterGuid() == observerObjGuid;
        }
        return false;
    }

    @Override
    public boolean isSensitive(long objGuid) {
        GameUnit u = owner.currentUnits.get(objGuid);
        if (u != null) {
            return gameUnitQueryService.isHero(u) || gameUnitQueryService.isMoving(u)
                || gameUnitQueryService.isInvisibleForSight(u);
        }
        ISSightObject sightObject = owner.sightRegistryCenter.getObject(objGuid);
        if (sightObject != null) {
            return sightObject.isSensitive(owner.sightContext);
        }
        return false;
    }
}
