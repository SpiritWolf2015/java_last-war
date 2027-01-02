package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;

/**
 * 第三阶段最小接线：让 `GameUnit` 通过 adapter 进入 `ISSightObject/ISSightLight` 契约，
 * 并把单位通知细节继续下沉到 `SightNotifyService`。
 */
public final class GameUnitSightAdapter implements ISSightObject, ISSightLight {

    /** 阵营关系判定服务，由构造期传入。 */
    private final CampRelationService campRelationService;

        private final long objGuid;

    public GameUnitSightAdapter(long objGuid, CampRelationService campRelationService) {
        this.campRelationService = campRelationService;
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
        if (target == null || !isInvisibleForSight(target)) {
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
        if (oc == null || tc == null || !campRelationService.isEnemy(oc, tc)) {
            return false;
        }
        return observer.getSightRevealCounter() <= 0;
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

    /** 读取单位的视野隐身状态，与 GameUnitQueryService.isInvisibleForSight 逐字等价。 */
    private boolean isInvisibleForSight(GameUnit unit) {
        if (unit.getSightInvisibleCounter() > 0) {
            return true;
        }
        BattleEffectChainAccess chain = unit.getBattleSession();
        UnitCapabilityProviderAccess provider = chain == null ? null : chain.capabilityProvider();
        return provider != null && provider.getBuffManager(unit).hasBuffType(BuffType.STEALTH);
    }

    @Override
    public boolean isSensitive(SightContext ctx) {
        GameUnit unit = resolveUnit(ctx);
        return unit != null && (unit.getObjectType() == GameObjectType.HERO
            || (unit.getMovement() != null && unit.getMovement().moving)
            || isInvisibleForSight(unit));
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
            return SightObjectConsts.DEFAULT_SIGHT_RANGE;
        }
        return Math.min((double) range, SightObjectConsts.MAX_SIGHT_RANGE);   // C++ 恒 3000，配置为空时亦为 3000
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
