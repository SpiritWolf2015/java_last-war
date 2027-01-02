package com.gzc.just.play.last.war.sceneserver.attribute;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;

/**
 * AttributeValue 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public final class AttributeValueWriteDao implements ProcessDao {

    @Inject
    public AttributeValueWriteDao() {
    }

    /** setModificationValue 的具名更新入口。 */
    public void setModificationValue(AttributeValue pojo, double value) {
        pojo.setModificationValue(value);
    }

    /** setPercentModification 的具名更新入口。 */
    public void setPercentModification(AttributeValue pojo, double value) {
        pojo.setPercentModification(value);
    }

    /** setBaseValue 的具名入口。 */
    public void setBaseValue(AttributeValue pojo, double arg0) {
        pojo.setBaseValue(arg0);
    }

    /** queryBaseValue 的具名入口。 */
    public double queryBaseValue(AttributeValue pojo) {
        return pojo.getBaseValue();
    }

    /** queryModificationValue 的具名入口。 */
    public double queryModificationValue(AttributeValue pojo) {
        return pojo.getModificationValue();
    }

    /** queryPercentModification 的具名入口。 */
    public double queryPercentModification(AttributeValue pojo) {
        return pojo.getPercentModification();
    }

    /** updateBaseValue 的具名入口。 */
    public void updateBaseValue(AttributeValue pojo, double arg0) {
        pojo.setBaseValue(arg0);
    }

    /** 创建 AttributeValue 值对象的具名入口。 */
    public AttributeValue create(AttributeType type, double baseValue) {
        AttributeValue pojo = new AttributeValue(type, baseValue);
        return pojo;
    }
}
