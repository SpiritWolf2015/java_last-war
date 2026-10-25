package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;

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
    private final int specialGroup;  // 0 表示非专用 sight，>0 表示专用 sight 的分组 ID

    public RangeSightObject(long rangeObjGuid,
                            long casterGuid,
                            int effectId,
                            int uniqueId,
                            Vector3 dir,
                            Position pos,
                            int campGroup) {
        this(rangeObjGuid, casterGuid, effectId, uniqueId, dir, pos, campGroup, 0);
    }

    public RangeSightObject(long rangeObjGuid,
                            long casterGuid,
                            int effectId,
                            int uniqueId,
                            Vector3 dir,
                            Position pos,
                            int campGroup,
                            int specialGroup) {
        this.rangeObjGuid = rangeObjGuid;
        this.casterGuid = casterGuid;
        this.effectId = effectId;
        this.uniqueId = uniqueId;
        this.dir = dir;
        this.pos = pos;
        this.campGroup = campGroup;
        this.specialGroup = specialGroup;
    }

    @Override
    public long getSightGuid() {
        return rangeObjGuid;
    }

    public long getObjGuid() {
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

    public int getSpecialGroup() {
        return specialGroup;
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
    public boolean isInSightContainer(CssSight sight, SightContext ctx) {
        if (sight == null) {
            return false;
        }
        // CAMP sight: 只有具备有效 Light 半径的 Range 才按阵营容器强制可见。
        // 未配置范围半径的普通 Range 仍按空间位置 seed，避免同阵营远端 watcher 收到不应收到的 RangeEnd。
        if (sight.isCampSight()) {
            if (campGroup > 0 && getLightDistance(ctx) > 0.0) {
                return sight.getCamp() != null && sight.getCamp().getCode() == campGroup;
            }
        }
        // SPECIAL sight: 判断是否为当前 scoped sight
        if (sight.getSpecialGroup() > 0) {
            return sight.getSpecialGroup() == specialGroup;
        }
        return false;
    }

    @Override
    public boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        if (watcherGuid <= 0 || ctx.getPlayerRegistry() == null) {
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
        ctx.getSightNotifyService().sendRangeAppear(watcherGuid, this);
    }

    @Override
    public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        ctx.getSightNotifyService().sendRangeDisappear(watcherGuid, this);
    }

    @Override
    public double getLightDistance(SightContext ctx) {
        BattleSession session = ctx.getSession();
        if (session == null) {
            return 0.0;
        }
        EffectConfig cfg = session.getSkillConfig().getEffectConfig(effectId);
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        RangeSightObject that = (RangeSightObject) o;
        return rangeObjGuid == that.rangeObjGuid;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(rangeObjGuid);
    }
}
