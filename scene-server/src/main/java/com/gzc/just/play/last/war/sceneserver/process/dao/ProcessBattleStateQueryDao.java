package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;

/**
 * BattleState 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessBattleStateQueryDao implements ProcessDao {

    @Inject
    public ProcessBattleStateQueryDao() {
    }

    /** getCode 的具名入口。 */
    public static int getCode(BattleState pojo) {
        return pojo.getCode();
    }

}
