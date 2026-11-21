package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** RemovePlayerCommand：owner 线程内重入本方法。 */
public class RemovePlayerCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    public RemovePlayerCommand(long playerId) {
        this.playerId = playerId;
    }

    @Override
    public void execute(BattleSession session) {
        session.removePlayer(playerId);
    }
}
