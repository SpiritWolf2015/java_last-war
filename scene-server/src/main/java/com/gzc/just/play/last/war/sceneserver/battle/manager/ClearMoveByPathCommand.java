package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** ClearMoveByPathCommand：owner 线程内重入本方法。 */
public class ClearMoveByPathCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    public ClearMoveByPathCommand(long playerId) {
        this.playerId = playerId;
    }

    @Override
    public void execute(BattleSession session) {
        session.clearMoveByPath(playerId);
    }
}
