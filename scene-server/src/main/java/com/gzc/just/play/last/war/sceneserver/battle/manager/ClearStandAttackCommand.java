package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** ClearStandAttackCommand：owner 线程内重入本方法。 */
public class ClearStandAttackCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    public ClearStandAttackCommand(long playerId) {
        this.playerId = playerId;
    }

    @Override
    public void execute(BattleSession session) {
        session.clearStandAttack(playerId);
    }
}
