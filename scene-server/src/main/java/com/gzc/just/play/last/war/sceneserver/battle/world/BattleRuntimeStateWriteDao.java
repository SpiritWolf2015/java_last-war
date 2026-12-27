package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;

/**
 * BattleRuntimeState 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class BattleRuntimeStateWriteDao implements InBattleDao {

    @Inject
    public BattleRuntimeStateWriteDao() {
    }

    /** 战斗运行时间的具名更新入口。 */
    public static void updateBattleTimeMillis(BattleRuntimeState pojo, long value) {
        pojo.setCurrentBattleTimeMillis(value);
    }

    /** setBattleState 的具名更新入口。 */
    public static void setBattleState(BattleRuntimeState pojo, BattleState value) {
        pojo.setBattleState(value);
    }

}
