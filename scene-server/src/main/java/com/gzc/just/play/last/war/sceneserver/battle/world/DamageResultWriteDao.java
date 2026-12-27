package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;

/**
 * DamageResult 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class DamageResultWriteDao implements InBattleDao {

    @Inject
    public DamageResultWriteDao() {
    }

    /** setOccurTime 的具名更新入口。 */
    public static void setOccurTime(DamageResult pojo, long value) {
        pojo.setOccurTime(value);
    }

}
