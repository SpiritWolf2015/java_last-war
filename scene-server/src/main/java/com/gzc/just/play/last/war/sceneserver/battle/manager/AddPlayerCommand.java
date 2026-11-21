package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** AddPlayerCommand：owner 线程内重入本方法。 */
public class AddPlayerCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    /** 重入参数 playerName。 */
    private final String playerName;

    public AddPlayerCommand(long playerId, String playerName) {
        this.playerId = playerId;
        this.playerName = playerName;
    }

    @Override
    public void execute(BattleSession session) {
        session.addPlayer(playerId, playerName);
    }
}
