package com.gzc.just.play.last.war.sceneserver.sight.object;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;

/**
 * 第二阶段对象化落地：把 trap/private effect/level object 等虚拟对象提升为真正的 sight object。
 */
public final class VirtualSightObject implements ISSightObject {

    public enum Category {
        TRAP,
        PRIVATE_EFFECT,
        LEVEL_OBJECT
    }

    private final long objGuid;
    private final Category category;
    private final long ownerObjGuid;
    private final int typeId;
    private final int uniqueId;
    private final Position pos;
    private final int specialGroup;  // 0 表示非专用 sight，>0 表示专用 sight 的分组 ID

    public VirtualSightObject(long objGuid,
                              Category category,
                              long ownerObjGuid,
                              int typeId,
                              int uniqueId,
                              Position pos) {
        this(objGuid, category, ownerObjGuid, typeId, uniqueId, pos, 0);
    }

    public VirtualSightObject(long objGuid,
                              Category category,
                              long ownerObjGuid,
                              int typeId,
                              int uniqueId,
                              Position pos,
                              int specialGroup) {
        this.objGuid = objGuid;
        this.category = category;
        this.ownerObjGuid = ownerObjGuid;
        this.typeId = typeId;
        this.uniqueId = uniqueId;
        this.pos = pos;
        this.specialGroup = specialGroup;
    }

    @Override
    public long getSightGuid() {
        return objGuid;
    }

    public Category getCategory() {
        return category;
    }

    public long getOwnerObjGuid() {
        return ownerObjGuid;
    }

    public int getTypeId() {
        return typeId;
    }

    public int getUniqueId() {
        return uniqueId;
    }

    public int getSpecialGroup() {
        return specialGroup;
    }

    public Position getPos() {
        return pos;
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
        if (ctx.isPlayerObserver(watcherGuid)) {
            return false;
        }
        if (category == Category.LEVEL_OBJECT) {
            return false;
        }
        long observerObjGuid = 0L;
        if (ctx.getPlayerRegistry() != null) {
            Long heroObjGuid = ctx.getPlayerRegistry().getPlayerToHeroObjGuidMap().get(watcherGuid);
            observerObjGuid = heroObjGuid != null ? heroObjGuid : 0L;
        }
        return observerObjGuid <= 0 || observerObjGuid != ownerObjGuid;
    }

    @Override
    public boolean isInSightContainer(CssSight sight, SightContext ctx) {
        // TODO: 根据 CssSight 类型判断是否属于该容器
        return false; // 暂时返回 false，后续再实现
    }

    @Override
    public boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        if (category == Category.LEVEL_OBJECT) {
            return true;
        }
        if (watcherGuid <= 0 || ctx.getPlayerRegistry() == null) {
            return false;
        }
        Long observerObjGuid = ctx.getPlayerRegistry().getPlayerToHeroObjGuidMap().get(watcherGuid);
        return observerObjGuid != null && observerObjGuid > 0 && observerObjGuid == ownerObjGuid;
    }

    @Override
    public boolean isSensitive(SightContext ctx) {
        return false;
    }

    @Override
    public void onAppearInSight(long watcherGuid, SightContext ctx) {
        // 当前阶段虚拟对象只承载可见性/AOI 锚点，不额外下发独立协议。
    }

    @Override
    public void onDisappearInSight(long watcherGuid, SightContext ctx) {
        // 当前阶段虚拟对象只承载可见性/AOI 锚点，不额外下发独立协议。
    }
}
