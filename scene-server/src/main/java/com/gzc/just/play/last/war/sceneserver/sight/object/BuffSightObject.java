package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;

/**
 * 第五阶段 child 对象化：把 Buff 作为显式的 sight child object 挂到父单位下面。
 */
public final class BuffSightObject implements ISSightObject {

    /** 阵营关系判定服务，由编译期图注入。 */
    private final CampRelationService campRelationService;

    private final long sightGuid;

    private final BuffInstance buff;

    public BuffSightObject(long sightGuid, BuffInstance buff, CampRelationService campRelationService) {
        this.campRelationService = campRelationService;
        this.sightGuid = sightGuid;
        this.buff = buff;
    }

    @Override
    public long getSightGuid() {
        return sightGuid;
    }

    public BuffInstance getBuff() {
        return buff;
    }

    public int getBuffId() {
        return buff != null ? buff.getBuffId() : 0;
    }

    public int getEffectId() {
        return buff != null && buff.getEffectConfig() != null ? buff.getEffectConfig().getEffectId() : 0;
    }

    public long getParentObjGuid() {
        GameUnit parent = resolveParent();
        return parent != null ? parent.getObjectId() : 0L;
    }

    @Override
    public double getSightX(SightContext ctx) {
        GameUnit parent = resolveParent();
        return parent != null ? parent.getPosX() : 0.0;
    }

    @Override
    public double getSightZ(SightContext ctx) {
        GameUnit parent = resolveParent();
        return parent != null ? parent.getPosZ() : 0.0;
    }

    @Override
    public boolean isSightVisible(SightContext ctx) {
        GameUnit parent = resolveParent();
        return parent != null && parent.isVisible() && !buff.isExpired();
    }

    @Override
    public boolean isInvisibleTo(long watcherGuid, SightContext ctx) {
        long parentObjGuid = getParentObjGuid();
        if (parentObjGuid <= 0) {
            return false;
        }
        return new GameUnitSightAdapter(parentObjGuid, campRelationService).isInvisibleTo(watcherGuid, ctx);
    }

    @Override
    public boolean isInSightContainer(CssSight sight, SightContext ctx) {
        long parentObjGuid = getParentObjGuid();
        if (parentObjGuid <= 0) {
            return false;
        }
        return new GameUnitSightAdapter(parentObjGuid, campRelationService).isInSightContainer(sight, ctx);
    }

    @Override
    public boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        long parentObjGuid = getParentObjGuid();
        if (parentObjGuid <= 0) {
            return false;
        }
        return new GameUnitSightAdapter(parentObjGuid, campRelationService).isAlwaysVisibleTo(watcherGuid, ctx);
    }

    @Override
    public boolean isSensitive(SightContext ctx) {
        return false;
    }

    @Override
    public void onAppearInSight(long watcherGuid, SightContext ctx) {
        ctx.getSightNotifyService().sendBuffAppear(watcherGuid, buff, resolveNowMillis(ctx));
    }

    @Override
    public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        ctx.getSightNotifyService().sendBuffDisappear(watcherGuid, buff);
    }

    private GameUnit resolveParent() {
        return buff != null ? buff.getTarget() : null;
    }

    private long resolveNowMillis(SightContext ctx) {
        long now = ctx != null ? ctx.getNowMillis() : 0L;
        if (now > 0L) {
            return now;
        }
        if (ctx != null && ctx.getIdentity() != null) {
            long battleNow = ctx.getIdentity().getCurrentBattleTimeMillis();
            if (battleNow > 0L) {
                return battleNow;
            }
        }
        return System.currentTimeMillis();
    }
}
