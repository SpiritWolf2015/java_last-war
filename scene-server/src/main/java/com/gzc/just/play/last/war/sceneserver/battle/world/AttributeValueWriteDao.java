package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * AttributeValue 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public final class AttributeValueWriteDao implements InBattleDao {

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
}
