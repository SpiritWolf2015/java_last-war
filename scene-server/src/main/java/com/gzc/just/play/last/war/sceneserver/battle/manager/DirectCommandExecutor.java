package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** 命令执行器：把命令绑定到本场战斗根对象后执行。 */
public class DirectCommandExecutor implements CommandExecutor {

    /** 本场战斗根对象。 */
    private final BattleSession owner;

    public DirectCommandExecutor(BattleSession owner) {
        this.owner = owner;
    }

    @Override
    public void execute(BattleCommand command) throws Exception {
        command.execute(owner);
    }
}
