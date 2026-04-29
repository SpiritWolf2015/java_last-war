package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType;

/**
 * 第二阶段对象化落地：把 Range 从 `SightSystem` 私有 model 提升为真正的 sight object/light。
 */
public final class RangeSightObject implements ISSightObject, ISSightLight {

    private final long rangeObjGuid;
    private final long casterGuid;
    private final int effectId;
    private final int uniqueId;
    private final Vector3 dir;
    private final Position pos;
    private final int campGroup;
    private final SightKey scopedSightKey;

    public RangeSightObject(long rangeObjGuid,
                            long casterGuid,
                            int effectId,
                            int uniqueId,
                            Vector3 dir,
                            Position pos,
                            int campGroup,
                            SightKey scopedSightKey) {
        this.rangeObjGuid = rangeObjGuid;
        this.casterGuid = casterGuid;
        this.effectId = effectId;
        this.uniqueId = uniqueId;
        this.dir = dir;
        this.pos = pos;
        this.campGroup = campGroup;
        this.scopedSightKey = scopedSightKey;
    }

    @Override
    public long getSightGuid() {
        return rangeObjGuid;
    }

    public long getCasterGuid() {
        return casterGuid;
    }

    public int getEffectId() {
        return effectId;
    }

    public int getUniqueId() {
        return uniqueId;
    }

    public Vector3 getDir() {
        return dir;
    }

    public Position getPos() {
        return pos;
    }

    public int getCampGroup() {
        return campGroup;
    }

    public SightKey getScopedSightKey() {
        return scopedSightKey;
    }

    @Override
    public double getSightX(SightContext ctx) {
        return pos != null ? pos.getX() : 0.0;
    }

    @Override
    public double getSightZ(SightContext ctx) {
        return pos != null ? pos.getZ() : 0.0;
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
    public boolean isInSightContainer(SightKey sightKey, SightContext ctx) {
        if (sightKey == null) {
            return false;
        }
        if (sightKey.getType() == SightType.CAMP) {
            return campGroup > 0 && campGroup == sightKey.getGroup();
        }
        if (sightKey.getType() == SightType.SPECIAL) {
            return scopedSightKey != null && scopedSightKey.equals(sightKey);
        }
        return false;
    }

    @Override
    public boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0 || scopedSightKey != null || ctx.getPlayerRegistry() == null) {
            return false;
        }
        Long observerObjGuid = ctx.getPlayerRegistry().getPlayerToHeroObjGuidMap().get(watcherGuid);
        return observerObjGuid != null && observerObjGuid > 0 && observerObjGuid == casterGuid;
    }

    @Override
    public boolean isSensitive(SightContext ctx) {
        return true;
    }

    @Override
    public void onAppearInSight(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0 || ctx.getSession().getBattleUnicastOutboundInternal() == null) {
            return;
        }
        GSToGC.RangeEffect msg = buildRangeMsg();
        ctx.getSession().getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE,
                msg.toByteArray());
    }

    @Override
    public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0 || ctx.getSession().getBattleUnicastOutboundInternal() == null) {
            return;
        }
        GSToGC.RangeEffectEnd msg = buildRangeEndMsg();
        ctx.getSession().getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE,
                msg.toByteArray());
    }

    @Override
    public double getLightDistance(SightContext ctx) {
        EffectConfig cfg = SkillConfigManager.getInstance().getEffectConfig(effectId);
        if (cfg == null) {
            return 0.0;
        }
        float r = Math.max(0f, cfg.getRangePar1());
        if (r <= 0f) {
            r = Math.max(0f, cfg.getRange());
        }
        if (r <= 0f) {
            return 0.0;
        }
        return Math.min((double) r, 200.0);
    }

    private GSToGC.RangeEffect buildRangeMsg() {
        GSToGC.RangeEffect.Builder b = GSToGC.RangeEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId);

        if (dir != null) {
            int angle = BattleMath.calcAngleDeg(dir);
            b.setDir(GSToGC.Dir.newBuilder().setAngle(angle).build());
        }
        if (pos != null) {
            b.setPos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(pos.getX()))
                    .setZ((int) Math.round(pos.getZ()))
                    .build());
        }
        return b.build();
    }

    private GSToGC.RangeEffectEnd buildRangeEndMsg() {
        return GSToGC.RangeEffectEnd.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd)
                .setGuid(casterGuid)
                .setUniqueid(uniqueId)
                .build();
    }
}
