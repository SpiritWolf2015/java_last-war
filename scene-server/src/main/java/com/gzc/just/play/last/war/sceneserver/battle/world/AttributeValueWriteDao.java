package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * AttributeValue 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class AttributeValueWriteDao implements InBattleDao {

    @Inject
    public AttributeValueWriteDao() {
    }

    /** setModificationValue 的具名更新入口。 */
    public static void setModificationValue(AttributeValue pojo, double value) {
        pojo.setModificationValue(value);
    }

    /** setPercentModification 的具名更新入口。 */
    public static void setPercentModification(AttributeValue pojo, double value) {
        pojo.setPercentModification(value);
    }

}
