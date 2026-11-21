package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** StartBattleCommand：owner 线程内重入本方法。 */
public class StartBattleCommand implements BattleCommand {

    public StartBattleCommand() {
    }

    @Override
    public void execute(BattleSession session) {
        session.startBattle();
    }
}
