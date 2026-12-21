package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
/** 结束战斗 command：在 owner 线程内执行终态写入与会话停止。 */
public class FinishBattleCommand implements BattleCommand {

    /** 承载结束流程的会话管理器。 */
    private final EnhancedBattleSessionManager owner;

    /** 战斗 ID。 */
    private final Long battleId;

    public FinishBattleCommand(EnhancedBattleSessionManager owner, Long battleId) {
        this.owner = owner;
        this.battleId = battleId;
    }

    @Override
    public void execute(BattleSession session) {
        owner.finishBattleInOwnerThread(battleId);
    }
}
