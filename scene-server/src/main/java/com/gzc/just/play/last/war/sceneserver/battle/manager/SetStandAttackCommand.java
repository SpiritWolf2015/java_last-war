package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetStandAttackCommand：owner 线程内重入本方法。 */
public class SetStandAttackCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    /** 重入参数 nowMillis。 */
    private final long nowMillis;

    public SetStandAttackCommand(long playerId, long nowMillis) {
        this.playerId = playerId;
        this.nowMillis = nowMillis;
    }

    @Override
    public void execute(BattleSession session) {
        session.setStandAttack(playerId, nowMillis);
    }
}
