package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

/**
 * 战斗内阵营编码查询入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public final class GameObjectCampQueryDao implements InBattleDao {

    @Inject
    public GameObjectCampQueryDao() {
    }

    /** getCode 的具名入口。 */
    public int getCode(GameObjectCamp pojo) {
        return pojo.getCode();
    }
}
