package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 玩家断线 command：委托玩家战斗状态服务清理。 */
public class PlayerDisconnectCommand implements BattleCommand {

    /** 玩家战斗状态服务。 */
    private final BattleService battleService;

    /** 用户 ID。 */
    private final long uid;

    public PlayerDisconnectCommand(BattleService battleService, long uid) {
        this.battleService = battleService;
        this.uid = uid;
    }

    @Override
    public void execute(BattleSession session) {
        battleService.handlePlayerDisconnection(uid);
    }
}
