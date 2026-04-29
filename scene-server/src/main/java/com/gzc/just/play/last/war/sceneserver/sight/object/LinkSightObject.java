package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

/**
 * 第二阶段对象化落地：把 Link 从 `SightSystem` 私有 model 提升为真正的 sight object。
 */
public final class LinkSightObject implements ISSightObject {

    private final long linkObjGuid;
    private final long casterGuid;
    private final long targetGuid;
    private final int effectId;
    private final int uniqueId;
    private final Position beginPos;
    private final boolean useCasterPosAsStartPoint;

    public LinkSightObject(long linkObjGuid,
                           long casterGuid,
                           long targetGuid,
                           int effectId,
                           int uniqueId,
                           Position beginPos,
                           boolean useCasterPosAsStartPoint) {
        this.linkObjGuid = linkObjGuid;
        this.casterGuid = casterGuid;
        this.targetGuid = targetGuid;
        this.effectId = effectId;
        this.uniqueId = uniqueId;
        this.beginPos = beginPos;
        this.useCasterPosAsStartPoint = useCasterPosAsStartPoint;
    }

    @Override
    public long getSightGuid() {
        return linkObjGuid;
    }

    public long getCasterGuid() {
        return casterGuid;
    }

    public long getTargetGuid() {
        return targetGuid;
    }

    public int getEffectId() {
        return effectId;
    }

    public int getUniqueId() {
        return uniqueId;
    }

    public Position getBeginPos() {
        return beginPos;
    }

    public boolean isUseCasterPosAsStartPoint() {
        return useCasterPosAsStartPoint;
    }

    @Override
    public double getSightX(SightContext ctx) {
        GameUnit target = resolveTarget(ctx);
        if (target != null) {
            return target.getPosX();
        }
        return beginPos != null ? beginPos.getX() : 0.0;
    }

    @Override
    public double getSightZ(SightContext ctx) {
        GameUnit target = resolveTarget(ctx);
        if (target != null) {
            return target.getPosZ();
        }
        return beginPos != null ? beginPos.getZ() : 0.0;
    }

    @Override
    public boolean isSightVisible(SightContext ctx) {
        return resolveTarget(ctx) != null;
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
        ctx.getSightNotifyService().sendLinkAppear(watcherGuid, this);
    }

    @Override
    public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        ctx.getSightNotifyService().sendLinkDisappear(watcherGuid, this);
    }

    private GameUnit resolveTarget(SightContext ctx) {
        if (ctx.getUnitRegistry() == null) {
            return null;
        }
        return ctx.getUnitRegistry().getUnitsMap().get(targetGuid);
    }
}
