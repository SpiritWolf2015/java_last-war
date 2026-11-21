package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;

/** SetBattleStateCommand：owner 线程内重入本方法。 */
public class SetBattleStateCommand implements BattleCommand {

    /** 重入参数 battleState。 */
    private final BattleState battleState;

    public SetBattleStateCommand(BattleState battleState) {
        this.battleState = battleState;
    }

    @Override
    public void execute(BattleSession session) {
        session.setBattleState(battleState);
    }
}
