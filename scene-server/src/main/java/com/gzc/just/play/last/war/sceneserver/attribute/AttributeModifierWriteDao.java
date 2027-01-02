package com.gzc.just.play.last.war.sceneserver.attribute;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;

/**
 * AttributeModifier 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public final class AttributeModifierWriteDao implements ProcessDao {

    @Inject
    public AttributeModifierWriteDao() {
    }

    /** setActive 的具名更新入口。 */
    public void setActive(AttributeModifier pojo, boolean value) {
        pojo.setActive(value);
    }

    /** queryAttributeType 的具名入口。 */
    public AttributeType queryAttributeType(AttributeModifier pojo) {
        return pojo.getAttributeType();
    }

    /** queryEndTime 的具名入口。 */
    public long queryEndTime(AttributeModifier pojo) {
        return pojo.getEndTime();
    }

    /** queryId 的具名入口。 */
    public String queryId(AttributeModifier pojo) {
        return pojo.getId();
    }

    /** queryModifierType 的具名入口。 */
    public ModifierType queryModifierType(AttributeModifier pojo) {
        return pojo.getModifierType();
    }

    /** queryName 的具名入口。 */
    public String queryName(AttributeModifier pojo) {
        return pojo.getName();
    }

    /** queryPercentValue 的具名入口。 */
    public double queryPercentValue(AttributeModifier pojo) {
        return pojo.getPercentValue();
    }

    /** queryValue 的具名入口。 */
    public double queryValue(AttributeModifier pojo) {
        return pojo.getValue();
    }

    /** queryActive 的具名入口。 */
    public boolean queryActive(AttributeModifier pojo) {
        return pojo.isActive();
    }
}
