package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifier;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * AttributeModifier 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class AttributeModifierWriteDao implements InBattleDao {

    @Inject
    public AttributeModifierWriteDao() {
    }

    /** setActive 的具名更新入口。 */
    public static void setActive(AttributeModifier pojo, boolean value) {
        pojo.setActive(value);
    }

}
