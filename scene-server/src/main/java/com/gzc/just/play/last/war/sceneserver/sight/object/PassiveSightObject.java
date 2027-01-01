package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;

/**
 * 第五阶段 child 对象化：把被动技能的 start-effect 可见性提升为显式 sight child object。
 */
public final class PassiveSightObject implements ISSightObject {

    /** 阵营关系判定服务，由编译期图注入。 */
    private final CampRelationService campRelationService;

    private final long sightGuid;

    private final PassiveSkillInstance passive;

    public PassiveSightObject(long sightGuid, PassiveSkillInstance passive, CampRelationService campRelationService) {
        this.campRelationService = campRelationService;
        this.sightGuid = sightGuid;
        this.passive = passive;
    }

    @Override
    public long getSightGuid() {
        return sightGuid;
    }

    public PassiveSkillInstance getPassive() {
        return passive;
    }

    public long getPassiveUniqueId() {
        return passive != null ? passive.getUniqueId() : 0L;
    }

    public long getParentObjGuid() {
        GameUnit parent = resolveParent();
        return parent != null ? parent.getObjectId() : 0L;
    }

    public int getPassiveSkillId() {
        PassiveSkillConfig cfg = passive != null ? passive.getCfg() : null;
        return cfg != null ? cfg.getPassiveSkillId() : 0;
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
        return parent != null && parent.isVisible() && !passive.isExpired();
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
        ctx.getSightNotifyService().sendPassiveAppear(watcherGuid, passive);
    }

    @Override
    public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        ctx.getSightNotifyService().sendPassiveDisappear(watcherGuid, passive);
    }

    private GameUnit resolveParent() {
        return passive != null ? passive.getOwner() : null;
    }
}
