package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** RegisterUnitCommand：owner 线程内重入本方法。 */
public class RegisterUnitCommand implements BattleCommand {

    /** 重入参数 unit。 */
    private final GameUnit unit;

    public RegisterUnitCommand(GameUnit unit) {
        this.unit = unit;
    }

    @Override
    public void execute(BattleSession session) {
        session.registerUnit(unit);
    }
}
