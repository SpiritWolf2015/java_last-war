package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 快速结束战斗 command：委托结束流程。 */
public class QuickBattleEndCommand implements BattleCommand {

    /** 玩家战斗状态服务。 */
    private final BattleService battleService;

    /** 战斗 ID。 */
    private final long battleId;

    /** 胜方阵营。 */
    private final int camp;

    /** 发起用户 ID。 */
    private final long uid;

    public QuickBattleEndCommand(BattleService battleService, long battleId, int camp, long uid) {
        this.battleService = battleService;
        this.battleId = battleId;
        this.camp = camp;
        this.uid = uid;
    }

    @Override
    public void execute(BattleSession session) {
        battleService.finishBattleById(battleId, camp, "quickBattleEnd:userId=" + uid);
    }
}
