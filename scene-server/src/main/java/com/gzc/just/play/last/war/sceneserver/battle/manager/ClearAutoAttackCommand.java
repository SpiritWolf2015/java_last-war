package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** ClearAutoAttackCommand：owner 线程内重入本方法。 */
public class ClearAutoAttackCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    public ClearAutoAttackCommand(long playerId) {
        this.playerId = playerId;
    }

    @Override
    public void execute(BattleSession session) {
        session.clearAutoAttack(playerId);
    }
}
