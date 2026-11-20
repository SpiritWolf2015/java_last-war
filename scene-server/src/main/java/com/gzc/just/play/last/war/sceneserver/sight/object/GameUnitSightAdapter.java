package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.space.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;

/**
 * 第三阶段最小接线：让 `GameUnit` 通过 adapter 进入 `ISSightObject/ISSightLight` 契约，
 * 并把单位通知细节继续下沉到 `SightNotifyService`。
 */
public final class GameUnitSightAdapter implements InBattleService, ISSightObject, ISSightLight {

    /**
     * 对齐 C++ `CSSGameUnit::GetLightDistance()`（`SceneServer/SSBattleMgr/SSGameUnit.h:154`）：
     * 所有单位（英雄 / 士兵 / 建筑 / 野怪）共用 3000 世界单位，硬编码、无配置来源。
     *
     * 注：早期这里是 35 / 200，其中 200 疑似误读了 `SSightTool.h:20` 的 `c_SightCellSize`（已废弃的
     * 格子化视野，全库无调用点）。map1001 的世界尺寸是 30000 x 20000，200 连一个建筑都罩不住。
     */
    private static final double DEFAULT_SIGHT_RANGE = 3000.0;

    private static final double MAX_SIGHT_RANGE = 3000.0;

    private final long objGuid;

    public GameUnitSightAdapter(long objGuid) {
        this.objGuid = objGuid;
    }

    @Override
    public long getSightGuid() {
        return objGuid;
    }

    public long getObserverObjGuid() {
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
        if (target == null || !GameUnitService.isInvisibleForSight(target)) {
            return false;
        }
        if (ctx.isPlayerObserver(watcherGuid)) {
            return false;
        }
        if (ctx.getPlayerLookup() == null || ctx.getUnitRegistry() == null) {
            return true;
        }

        Long heroObjGuid = ctx.getPlayerLookup().getPlayerToHeroObjGuidMap().get(watcherGuid);
        GameUnit observer = (heroObjGuid != null && heroObjGuid > 0)
            ? ctx.getUnitRegistry().getUnitsMap().get(heroObjGuid)
            : null;
        if (observer == null) {
            return true;
        }

        GameObjectCamp oc = observer.getCamp();
        GameObjectCamp tc = target.getCamp();
        if (oc == null || tc == null || !CampRelationService.isEnemy(oc, tc)) {
            return false;
        }
        return !GameUnitService.canRevealInvisibleForSight(observer);
    }

    /**
     * 对齐 C++ 的 owner 旁路：`SSBattle_Scene.cpp:66-68` 在 `EnterBattle` 里
     * `AddSightLight(pcGO, pcGO, campId)` → `SSight.cpp:42-46` 把单位的 owner 设成**本阵营那个 CSSight**；
     * `SSightMgr.cpp:79-81`（入场即发 Appear）与 `:238-241`（不做移除）因此对该阵营所有 watcher
     * **永久可见、跳过距离判定**。敌方才走 3000 距离圆。
     */
    @Override
    public boolean isInSightContainer(CssSight sight, SightContext ctx) {
        if (sight == null || !sight.isCampSight()) {
            return false;
        }
        GameUnit unit = resolveUnit(ctx);
        if (unit == null || unit.getCamp() == null) {
            return false;
        }
        return unit.getCamp() == sight.getCamp();
    }

    @Override
    public boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0 || ctx.getPlayerLookup() == null) {
            return false;
        }
        GameUnit unit = resolveUnit(ctx);
        if (unit == null) {
            return false;
        }
        Long observerObjGuid = ctx.getPlayerLookup().getPlayerToHeroObjGuidMap().get(watcherGuid);
        return observerObjGuid != null && observerObjGuid > 0 && observerObjGuid == unit.getMasterGuid();
    }

    @Override
    public boolean isSensitive(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        return unit != null && (GameUnitService.isHero(unit) || GameUnitService.isMoving(unit)
            || GameUnitService.isInvisibleForSight(unit));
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
        return Math.min((double) range, MAX_SIGHT_RANGE);   // C++ 恒 3000，配置为空时亦为 3000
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
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        GameUnitSightAdapter that = (GameUnitSightAdapter) o;
        return objGuid == that.objGuid;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(objGuid);
    }
}
