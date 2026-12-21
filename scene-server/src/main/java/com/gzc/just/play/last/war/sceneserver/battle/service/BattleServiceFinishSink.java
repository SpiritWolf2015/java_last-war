package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishSink;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;

/** 战斗结束出口实现：把 battle 线程内的结束请求交回 BattleService 执行。 */
public class BattleServiceFinishSink implements BattleFinishSink {

    /** 执行结束流程的玩家战斗状态服务。 */
    private final BattleService owner;

    public BattleServiceFinishSink(BattleService owner) {
        this.owner = owner;
    }

    @Override
    public void requestFinish(long battleId, int winnerCamp, String reason) {
        owner.finishBattleById(battleId, winnerCamp, reason);
    }
}
