package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 英雄道具槽写入规则的只读窄接口：由 HeroGoodsSlotService 承接，
 * 供跨契约族调用方持有，避免直接引用 ProcessService 实现类型。
 */
public interface HeroGoodsSlotAccess {

    void setGoodsSlot(Hero hero, int pos, int skillId, int count);

    void setGoodsSlot(Hero hero, int pos, int skillId, int count, boolean ifComposed);

    void setGoodsSlot(Hero hero, int pos, int skillId, int count, boolean ifComposed, int specialFlag);

    void setGoodsSlot(Hero hero, int pos, int goodsTypeId, int skillId, int count);

    void setGoodsSlot(Hero hero, int pos, int goodsTypeId, int skillId, int count, boolean ifComposed);

    void setGoodsSlot(Hero hero, int pos, int goodsTypeId, int skillId, int count, boolean ifComposed, int specialFlag);

}
