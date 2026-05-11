package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightGroup;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey;

/**
 * 第三阶段最小接线：让 `GameUnit` 通过 adapter 进入 `ISSightObject/ISSightLight` 契约，
 * 并把单位通知细节继续下沉到 `SightNotifyService`。
 */
public final class GameUnitSightAdapter implements ISSightObject, ISSightLight {

    private static final double DEFAULT_SIGHT_RANGE = 35.0;
    private static final double MAX_SIGHT_RANGE = 200.0;

    private final long objGuid;

    public GameUnitSightAdapter(long objGuid) {
        this.objGuid = objGuid;
    }

    @Override
    public long getSightGuid() {
        return objGuid;
    }

    @Override
    public double getSightX(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        return unit != null ? unit.getPosX() : 0.0;
    }

    @Override
    public double getSightZ(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        return unit != null ? unit.getPosZ() : 0.0;
    }

    @Override
    public boolean isSightVisible(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        return unit != null && unit.isVisible();
    }

    @Override
    public boolean isInvisibleTo(long watcherGuid, SightContext ctx) {
        GameUnit target = resolveUnit(ctx);
        if (target == null || !target.isInvisibleForSight()) {
            return false;
        }
        if (ctx.isPlayerObserver(watcherGuid)) {
            return false;
        }
        if (ctx.getPlayerRegistry() == null || ctx.getUnitRegistry() == null) {
            return true;
        }

        Long heroObjGuid = ctx.getPlayerRegistry().getPlayerToHeroObjGuidMap().get(watcherGuid);
        GameUnit observer = (heroObjGuid != null && heroObjGuid > 0)
                ? ctx.getUnitRegistry().getUnitsMap().get(heroObjGuid)
                : null;
        if (observer == null) {
            return true;
        }

        GameObjectCamp oc = observer.getCamp();
        GameObjectCamp tc = target.getCamp();
        if (oc == null || tc == null || !GameObjectCamp.isEnemy(oc, tc)) {
            return false;
        }
        return !observer.canRevealInvisibleForSight();
    }

    @Override
    public boolean isInSightContainer(SightKey sightKey, SightContext ctx) {
        if (sightKey == null || sightKey.getGroupType() != SightGroup.CAMP) {
            return false;
        }
        GameUnit unit = resolveUnit(ctx);
        GameObjectCamp camp = unit != null ? unit.getCamp() : null;
        return camp != null && camp.getCode() == sightKey.getGroup();
    }

    @Override
    public boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0 || ctx.getPlayerRegistry() == null) {
            return false;
        }
        GameUnit unit = resolveUnit(ctx);
        if (unit == null) {
            return false;
        }
        Long observerObjGuid = ctx.getPlayerRegistry().getPlayerToHeroObjGuidMap().get(watcherGuid);
        return observerObjGuid != null && observerObjGuid > 0 && observerObjGuid == unit.getMasterGuid();
    }

    @Override
    public boolean isSensitive(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        return unit != null && (unit.isHero() || unit.isMoving() || unit.isInvisibleForSight());
    }

    @Override
    public void onAppearInSight(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0) {
            return;
        }
        GameUnit unit = resolveUnit(ctx);
        ctx.getSightNotifyService().sendUnitAppear(watcherGuid, unit, ctx.getNowMillis(), true);
    }

    @Override
    public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0) {
            return;
        }
        GameUnit unit = resolveUnit(ctx);
        ctx.getSightNotifyService().sendUnitDisappear(watcherGuid, unit, ctx.getNowMillis());
    }

    @Override
    public double getLightDistance(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        if (unit == null || unit.isDead() || !unit.isVisible()) {
            return 0.0;
        }
        long range = unit.getVisibilityRange();
        if (range <= 0) {
            return DEFAULT_SIGHT_RANGE;
        }
        return Math.min((double) range, MAX_SIGHT_RANGE);
    }

    @Override
    public boolean isLightActive(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        return unit != null && !unit.isDead() && unit.isVisible();
    }

    private GameUnit resolveUnit(SightContext ctx) {
        if (ctx.getUnitRegistry() == null) {
            return null;
        }
        return ctx.getUnitRegistry().getUnitsMap().get(objGuid);
    }

    /**
     * 基于 objGuid 判断相等性，确保 {@link Sight#removeSightLight} 能正确移除光源。
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GameUnitSightAdapter that = (GameUnitSightAdapter) o;
        return objGuid == that.objGuid;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(objGuid);
    }
}
